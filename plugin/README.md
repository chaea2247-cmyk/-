# CaeaCore

Paper 1.21.4 / Java 21용 서버 경제 플러그인입니다.

## 현재 구현
- SQLite 영구 저장
- 첫 접속 계정 생성 및 시작 현금 100,000원 지급
- /돈: 현금·은행·총자산 확인
- /송금 <플레이어> <금액>: 접속 중인 플레이어에게 송금
- /입금 <금액>, /출금 <금액>
- /회사 설립 <이름>: 50,000원으로 회사 설립
- /회사 정보: 본인 소유 회사 정보
- /세금: 국고 및 세율 조회
- /세금 설정 <0~50>: 관리자 세율 설정

## 빌드
Java 21과 Gradle 8.10 이상이 필요합니다.
```powershell
cd plugin
gradle clean build
```
결과물: `plugin/build/libs/CaeaCore-0.1.0.jar`

GitHub Actions에서도 자동 빌드되며 Actions의 빌드 작업에서 JAR artifact를 받을 수 있습니다.

## 설치
빌드된 JAR을 `server/plugins/`에 복사한 뒤 서버를 재시작하세요.
플러그인 데이터는 `server/plugins/CaeaCore/economy.db`에 저장됩니다.

> 아직 주식 거래소, 회사 직원/급여, 토지, 상점, 세금 자동 징수는 구현되지 않았습니다. 다음 버전에서 순차적으로 확장합니다.
