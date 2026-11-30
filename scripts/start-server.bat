@echo off
setlocal
cd /d "%~dp0..\server"
if not exist paper.jar (
  echo Paper 서버가 없습니다. 먼저 scripts\setup-server.ps1 을 실행하세요.
  pause
  exit /b 1
)
call start.bat
