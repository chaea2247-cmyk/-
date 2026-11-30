# Caea RealWorld

Minecraft Java Edition **1.21.4** 현실경제 도시 서버 프로젝트입니다.

- 서버: Paper 1.21.4 / Java 21
- 개발 환경: Windows 10
- 경제 단위: 대한민국 원(KRW)
- 핵심 플러그인: CaeaCore (Java + SQLite)

## Windows 10 빠른 시작

1. Java 21 x64를 설치합니다.
2. 이 저장소를 ZIP으로 내려받아 압축을 풉니다.
3. 프로젝트 폴더에서 PowerShell을 열고 실행합니다.
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\setup-server.ps1
   ```
4. 생성된 `server\start.bat`을 실행합니다.
5. `server\eula.txt`를 열어 Minecraft EULA를 읽고 동의할 때만 `eula=true`로 변경합니다.
6. `server\start.bat`을 다시 실행합니다.
7. 서버 콘솔에서 본인 Java Edition 닉네임을 등록합니다.
   ```text
   whitelist add <닉네임>
   op <닉네임>
   ```
8. Minecraft Java 1.21.4 멀티플레이에서 주소 `localhost`로 접속합니다.

## CaeaCore 플러그인

소스 위치: `plugin/`

현재 구현:
- SQLite 기반 영구 계정 저장
- 첫 접속 시 현금 100,000원 지급
- `/돈`: 현금·은행·총자산 확인
- `/송금 <플레이어> <금액>`: 온라인 플레이어 송금
- `/입금 <금액>`, `/출금 <금액>`
- `/회사 설립 <이름>`: 설립 비용 50,000원
- `/회사 정보`: 내 회사 확인
- `/세금`: 국고와 세율 조회
- `/세금 설정 <0~50>`: 관리자 세율 설정

### 플러그인 빌드 및 설치

GitHub의 **Actions → Build CaeaCore** 실행 결과에서 `CaeaCore-1.21.4` artifact를 내려받아 압축을 풉니다. 생성된 JAR 파일을 `server\plugins\` 폴더에 넣고 서버를 재시작합니다. 또는 Java 21과 Gradle 8.10.2 이상이 설치되어 있다면:

```powershell
cd plugin
gradle clean build
```

결과: `plugin\build\libs\CaeaCore-0.1.0.jar`

## 다음 확장 대상

주식 거래소, 기업 직원·급여, 부동산·토지 소유권, 상점 거래, 세금 자동 징수, 도시 교통과 행정 시스템은 후속 구현 대상입니다. 현재 저장소는 완성된 전체 게임 서버가 아니라 실제 실행 가능한 서버 기반과 첫 경제 플러그인입니다.

## 주의

- 서버 JAR과 월드 파일은 저장소에 포함하지 않습니다. 설정 스크립트가 공식 Paper 다운로드 API에서 1.21.4 서버 파일을 내려받습니다.
- 개발용 기본 설정은 `online-mode=true`, 화이트리스트 활성화입니다. 이를 보안상 이유 없이 끄지 마세요.
- Minecraft EULA에 동의하지 않았다면 서버를 실행하지 마세요.
- 실제 PC에서 빌드·실행 테스트를 마치기 전까지 오류가 없다고 보장할 수 없습니다.
