# 데모 배포용 (Railway Hobby + TiDB Cloud Starter)

> **데모 배포용 문서.** 2026-12-14 포트폴리오 전용으로 바꾸면서 개발 단계에서는 상시 배포를 하지 않는다(비용 0원). 개발과 테스트몰 설치는 [LOCAL_DEV.md](LOCAL_DEV.md)(로컬 실행 + ngrok 무료 터널)로 한다. Railway 배포 여부는 개발이 끝난 뒤 데모용으로 다시 정한다. 아래 절차는 그때 쓰려고 남겨 둔다.

데모 배포를 하면 카페24 개발자센터의 App URL과 Redirect URI를 터널 주소에서 Railway 도메인으로 바꿔야 한다(5번).

## 순서

1. **TiDB Cloud Starter**: 클러스터에 `cafe24_review` 데이터베이스를 만들고 접속 정보(host, user, password)를 받는다.
2. **Railway 프로젝트**: GitHub 저장소 `cafe24-review-app`을 연결한다. `railway.json`이 Dockerfile 빌드와 `/actuator/health` 헬스체크를 지정한다.
3. **변수(1차, 더미 카페24 값)**: 아래 표대로 넣는다. 카페24 값은 아직 없으니 `CAFE24_CLIENT_ID=pending`, `CAFE24_CLIENT_SECRET=pending`으로 둔다. 앱은 기동되고 헬스체크가 통과한다.
4. **도메인**: Settings > Networking에서 Railway 도메인을 생성한다(HTTPS 자동).
5. **카페24 개발자센터 주소 변경**(앱은 LOCAL_DEV.md에서 이미 등록됨): STEP 1 개발정보관리에서 아래 값으로 바꾼다
   - App URL: `https://<도메인>/cafe24/launch`
   - Redirect URI: `https://<도메인>/cafe24/oauth/callback`
   - 권한: `application.yml`의 `cafe24.scopes` 목록과 대조해 이름을 확정한다(미확인).
6. **변수(2차, 실제 값)**: `CAFE24_CLIENT_ID`, `CAFE24_CLIENT_SECRET`, `CAFE24_REDIRECT_URI`를 실제 값으로 바꾸고 재배포한다. 서명 방식은 확정됐으니 `CAFE24_LAUNCH_HMAC_MODE`는 넣지 않는다(기본 ENFORCE). 서명 문제를 진단할 때만 `REPORT_ONLY`와 `ALLOW_INSECURE_LAUNCH=true`를 함께 잠깐 넣는다. prod 프로필에서 REPORT_ONLY만 넣으면 앱이 기동을 거부한다.
7. **CI 연동**: Railway 서비스 설정에서 "Wait for CI"를 켜서 GitHub Actions가 통과한 커밋만 배포되게 한다.
8. **테스트몰 설치**: 테스트몰에서 앱을 실행하고 INFO `launch verified ... matched_schemes=[...]`가 찍히는지 본다. 403이 나면 위처럼 잠깐 `REPORT_ONLY`로 두고 WARN `launch verification mismatch`의 `matched_schemes`로 원인을 본 뒤 `ENFORCE`로 돌리고 `ALLOW_INSECURE_LAUNCH`를 지운다. 로그에는 hmac 값, user_id, user_name이 남지 않는다.
9. **심사 요청 전**: [REVIEW_CHECKLIST.md](REVIEW_CHECKLIST.md)를 전부 확인한다.

## 변수

| 이름 | 값 |
|---|---|
| `DB_URL` | `jdbc:mysql://<host>:4000/cafe24_review?sslMode=VERIFY_IDENTITY` |
| `DB_USERNAME`, `DB_PASSWORD` | TiDB 접속 정보 |
| `TOKEN_ENCRYPTION_KEY` | `openssl rand -base64 32` 결과. 바꾸면 모든 몰이 재연결해야 한다 |
| `CAFE24_CLIENT_ID`, `CAFE24_CLIENT_SECRET` | 개발자센터 앱 정보 |
| `CAFE24_REDIRECT_URI` | `https://<도메인>/cafe24/oauth/callback` |
| `CAFE24_LAUNCH_HMAC_MODE` | 기본 `ENFORCE`. 테스트몰 확인 중에만 `REPORT_ONLY` |
| `ALLOW_INSECURE_LAUNCH` | prod에서 `REPORT_ONLY`를 허용하는 플래그. 확인이 끝나면 반드시 삭제 |

`PORT`는 Railway가 넣어 준다. `SPRING_PROFILES_ACTIVE=prod`는 Dockerfile에 들어 있다(쿠키 Secure·SameSite=None, JSON 로그).

## 메모리

로컬에서 prod 프로필로 띄웠을 때 RSS 약 290MB(힙 상한 256MB). Hobby 요금은 사용량 과금이라 메모리가 곧 비용이다. 몰이 늘어 힙이 부족하면 Dockerfile의 `-Xmx`부터 조정한다.

## 롤백

Railway Deployments 탭에서 이전 배포를 Redeploy. DB 마이그레이션(Flyway)은 되돌리지 않으므로 스키마 변경은 항상 이전 버전 코드와 호환되게 만든다.
