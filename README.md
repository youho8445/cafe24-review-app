# cafe24-review-app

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

## 확인된 것과 남은 것

- **실행 hmac 서명 방식 (확정, 2026-12-15)**: 공식 문서에서 서명 대상 문자열을 찾지 못해 2차 자료 방식(쿼리에서 `hmac`을 뺀 원문, HMAC-SHA256, client secret, base64)으로 구현했고, 테스트몰 실제 실행으로 확인했다. `REPORT_ONLY` 설치 때 불일치 로그가 없었고, `ENFORCE`로 실행해도 통과했다. `REPORT_ONLY`는 진단용으로 남겨 둔다. prod 프로필에서는 `ALLOW_INSECURE_LAUNCH=true` 없이 기동되지 않고, 로그에는 hmac 값과 user_id·user_name이 가려진 채 후보 방식 중 맞은 것의 이름(`matched_schemes`)이 남는다.
- **timestamp 단위**: 실제 요청이 ±2시간 안에서 통과했다. 자릿수는 기록하지 않아 초(10자리)·밀리초(13자리)를 모두 받는다.
- **권한(scope) (미확정)**: 개발자센터 권한 목록에서 상점·주문 읽기, 게시판·앱 읽기+쓰기는 확인했다. 적립금(`mall.read_mileage`, `mall.write_mileage`)은 권한 안내에는 있으나 추가 목록에 없어 아직 받지 못했다. 그동안 테스트몰은 `CAFE24_SCOPES`에서 적립금을 빼고 실행한다.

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
