# Caea RealWorld

Minecraft Java Edition 1.21.4 현실경제 서버 프로젝트입니다.

## 목표
- Paper 1.21.4 서버 (Java 21)
- 원화 기반 경제 및 은행
- 기업·고용·급여
- 주식시장·정부·세금
- 부동산·상점·도시 생활

## 빠른 시작 (Windows 10)
1. Java 21 x64를 설치합니다.
2. 저장소를 PC에 다운로드하거나 Git으로 clone 합니다.
3. `scripts\setup-server.ps1`을 PowerShell에서 실행합니다.
4. `server\start.bat`을 실행합니다.
5. 처음 실행 후 `eula.txt`를 확인하고 Minecraft EULA에 동의한 경우에만 `eula=true`로 바꿉니다.
6. `server\start.bat`을 다시 실행합니다.

## 주의
- Paper 서버 JAR과 월드 데이터는 용량 및 라이선스/배포 특성상 저장소에 커밋하지 않습니다. 설정 스크립트가 공식 Paper API에서 1.21.4 최신 빌드를 조회해 다운로드합니다.
- 기본 서버는 `localhost`로 접속합니다.
- 초기 개발용 서버는 `online-mode=true` 및 `white-list=true`를 유지합니다.
- 운영 전 백업, 권한, 방화벽, 보안 설정을 점검하세요.

## 프로젝트 구조
```text
.
├── README.md
├── .gitignore
├── server/
│   ├── server.properties.example
│   └── bukkit.yml
├── scripts/
│   ├── setup-server.ps1
│   └── start-server.bat
└── plugins/
    └── README.md
```

## 개발 계획
1. Paper 서버 기동 및 설정
2. CaeaCore 경제 엔진 (SQLite, 원화, 거래 원장)
3. 은행·기업·고용·급여
4. 주식·정부·세금
5. 부동산·상점·도시 시스템

각 단계는 실제 빌드 및 테스트 후 확장합니다.
