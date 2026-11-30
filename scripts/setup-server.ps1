#requires -Version 5.1
$ErrorActionPreference = "Stop"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$ProjectRoot = Split-Path -Parent $PSScriptRoot
$ServerDir = Join-Path $ProjectRoot "server"
$Version = "1.21.4"
$UserAgent = "CaeaRealWorld/0.1 (https://github.com/chaea2247-cmyk/-)"

Write-Host "=== Caea RealWorld server setup ===" -ForegroundColor Cyan
$java = Get-Command java -ErrorAction SilentlyContinue
if (-not $java) {
    throw "Java를 찾을 수 없습니다. Java 21 x64 JDK를 설치하고 새 PowerShell 창을 열어 주세요."
}
$versionOutput = (& java -version 2>&1 | Out-String)
Write-Host $versionOutput
if ($versionOutput -notmatch '"21\.') {
    throw "Java 21이 필요합니다. 현재 Java 버전을 확인해 주세요."
}

New-Item -ItemType Directory -Force -Path $ServerDir | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $ServerDir "plugins") | Out-Null

Write-Host "Paper $Version 최신 안정 빌드 정보를 확인합니다..."
$apiUrl = "https://fill.papermc.io/v3/projects/paper/versions/$Version/builds?channel=STABLE&limit=1"
$buildInfo = Invoke-RestMethod -Uri $apiUrl -Headers @{ "User-Agent" = $UserAgent } -TimeoutSec 30
$build = @($buildInfo | Select-Object -First 1)[0]
if (-not $build -or -not $build.downloads.'server:default'.url) {
    throw "Paper $Version 안정 빌드를 찾지 못했습니다."
}

$download = $build.downloads.'server:default'
$jarPath = Join-Path $ServerDir "paper.jar"
Write-Host "Paper build $($build.id) 다운로드 중..."
Invoke-WebRequest -Uri $download.url -Headers @{ "User-Agent" = $UserAgent } -OutFile $jarPath -UseBasicParsing -TimeoutSec 180
if (-not (Test-Path $jarPath) -or (Get-Item $jarPath).Length -lt 1000000) {
    throw "Paper 다운로드 파일이 없거나 비정상적으로 작습니다."
}

if ($download.checksums.sha256) {
    $actualHash = (Get-FileHash -Path $jarPath -Algorithm SHA256).Hash.ToLowerInvariant()
    $expectedHash = $download.checksums.sha256.ToLowerInvariant()
    if ($actualHash -ne $expectedHash) {
        Remove-Item $jarPath -Force
        throw "Paper SHA-256 검증에 실패했습니다. 파일을 삭제했습니다."
    }
}

$propertiesSource = Join-Path $ServerDir "server.properties.example"
$propertiesTarget = Join-Path $ServerDir "server.properties"
if (-not (Test-Path $propertiesTarget)) {
    Copy-Item $propertiesSource $propertiesTarget
}
$startBat = @'
@echo off
chcp 65001 >nul
title Caea RealWorld - Minecraft 1.21.4
cd /d "%~dp0"
where java >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Java 21을 찾을 수 없습니다.
  pause
  exit /b 1
)
java -Xms2G -Xmx4G -jar paper.jar --nogui
echo.
echo 서버가 종료되었습니다. 위 오류 내용을 확인하세요.
pause
'@
Set-Content -Path (Join-Path $ServerDir "start.bat") -Value $startBat -Encoding ASCII

Write-Host ""
Write-Host "설치 완료! Paper build $($build.id)" -ForegroundColor Green
Write-Host "서버 폴더: $ServerDir"
Write-Host "다음: server\start.bat 실행 → eula.txt 확인 → 동의 시 eula=true → 다시 실행"
