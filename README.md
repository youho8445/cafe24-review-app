# cafe24-review-app

> **상태 (2026-12-16 종료)**: 개발 범위: 설치·OAuth·토큰 갱신·실행 서명 검증까지 구현 후 종료(포트폴리오용). 리뷰 수집 기능은 미구현.

카페24 쇼핑몰용 구매 후기 수집 앱. 포트폴리오 전용 프로젝트. 1주차 범위는 설치(OAuth), 토큰 보관·갱신, 재연결 화면, CI.

## 스택

Java 21, Spring Boot 4.2, JdbcClient, Flyway, TiDB(MySQL 호환, 로컬은 Docker, 클라우드는 TiDB Cloud Starter). 개발 중에는 상시 배포 없이 로컬 + ngrok 무료 터널로 카페24 테스트 설치를 한다(비용 0원).

## 구조

| 경로 | 하는 일 |
|---|---|
| `install/` | 앱 실행(`/cafe24/launch`) → 동의 화면 → 콜백(`/cafe24/oauth/callback`). state는 DB에 10분, 1회용 |
| `token/` | 토큰 AES-256-GCM 암호화 저장, 만료 10분 전 호출 시점 갱신, 하루 1회 장기 미사용 몰 갱신, 행 잠금으로 동시 갱신 1회 보장 |
| `cafe24/` | OAuth·Admin API 클라이언트, 실행 hmac 검증, 401 → 갱신 1회 → 재시도 → 실패 시 재인증 필요 |
| `web/` | 대시보드, 재연결 화면(`/app/reconnect`) |

토큰 갱신을 2시간마다 전 몰에 돌리지 않는다. 호출할 때 만료가 가까우면 갱신하고, refresh token(2주)이 3일 안에 끝나는 몰만 매일 04:00(KST)에 갱신한다. 카페24 토큰 요청 수를 몰당 하루 1회 수준으로 줄이기 위해서다.

## 실행 hmac 서명 방식 (2026-12-15)

- **확정**: 인코딩·base64·초. 서명 대상은 받은 쿼리에서 `hmac`만 뺀 나머지를 URL 인코딩된 원문 그대로 `&`로 이은 값이다. HMAC-SHA256, 키는 Client Secret, 결과는 base64다. timestamp는 10자리 초만 받고(허용 오차 ±2시간), 13자리(밀리초)는 거부한다.
- **순서는 구분 불가 → 두 순서 허용**: 받은 순서와 키 정렬 순서 중 하나만 맞으면 통과시킨다. 둘 다 Client Secret이 있어야 만들 수 있는 서명이라 보안 손실은 없고, 카페24가 보내는 순서를 바꿔도 깨지지 않는다.
- **판단 근거(테스트 쇼핑몰 실행 로그)**: `launch verified mall_id=<테스트 쇼핑몰> timestamp_digits=10 matched_schemes=[received-order/raw/base64, sorted/raw/base64]`. 카페24가 파라미터를 이미 키 순서로 보내서 두 순서가 같은 문자열이 됐다. 디코딩 값과 hex 후보는 맞지 않았다. 공식 문서에서는 순서 명세를 찾지 못했다.
- 검증 성공 시 INFO `launch verified ... matched_schemes=[...]` 로그는 유지한다. 두 후보 중 하나만 찍히는 실행이 나오면 그 순서만 받도록 다시 정리한다. 로그에는 hmac 값, Client Secret, user_id·user_name이 남지 않는다.
- 운영은 `ENFORCE`다. prod 프로필에서 `REPORT_ONLY`는 `ALLOW_INSECURE_LAUNCH=true` 없이는 기동되지 않는다.

## 미확정

- **권한(scope)**: 개발자센터 권한 목록에서 상점·주문 읽기, 게시판·앱 읽기+쓰기는 확인했다.
- **적립금 권한 (받지 못함)**: 공식 API 문서상 이름은 `mall.read_mileage`(적립금 조회, 예: `GET /points`)와 `mall.write_mileage`(지급·차감, `POST /points`)다. 문서에는 별도 신청이나 승인 조건이 적혀 있지 않다. 그러나 이 개발사 계정의 개발자센터 권한 추가 목록에는 적립금이 없다(권한 적용범위 안내 표에는 있다). 개인 개발사가 받을 수 있는지, 받으려면 무엇이 필요한지는 확인하지 못했다. 그래서 **적립금 지급 기능은 WireMock으로 카페24 응답을 흉내 낸 테스트로만 검증**하고, 실제 쇼핑몰 지급은 검증 범위에서 뺀다. 테스트몰은 `CAFE24_SCOPES`에서 적립금을 빼고 실행한다.

## 테스트

```sh
./gradlew test             # 단위 테스트
./gradlew integrationTest  # Docker 필요. TiDB(Testcontainers) + WireMock으로 카페24 흉내
./gradlew check            # 둘 다 + 포맷 검사(CI가 돌리는 것)
./gradlew spotlessApply    # 포맷 맞추기
```

통합 테스트가 재현하는 것: 설치, state 재사용·만료 거절, 서명 불일치 403, 1시간 55분 후 갱신과 refresh token 회전, 동시 요청 시 갱신 1회, 401 후 갱신·재시도, 갱신 후 401이면 재인증 필요, 앱 갱신 상한, 장기 미사용 몰 갱신, refresh 거절 → 재연결 화면 → 다시 연결.

## pre-push 게이트(aigate)

`aigate.config.json`이 들어 있다. 설치는 [aigate README](https://github.com/youho8445/aigate) 순서대로 tarball을 `vendor/`에 넣고 `npm install --save-dev ./vendor/aigate-<version>.tgz`, `npx aigate install`. 로컬 게이트는 컴파일·단위 테스트·포맷만 보고, Docker가 필요한 통합 테스트는 CI가 맡는다.

## 실행·배포·심사

- [docs/LOCAL_DEV.md](docs/LOCAL_DEV.md): 로컬 실행 + ngrok 무료 터널로 테스트몰 설치 (Windows 기준, 개발 단계 기본)
- [docs/DEPLOY.md](docs/DEPLOY.md): 데모 배포용(Railway). 개발 완료 후 다시 결정
- [docs/REVIEW_CHECKLIST.md](docs/REVIEW_CHECKLIST.md)
