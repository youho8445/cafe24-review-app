# 로컬 실행 + 무료 HTTPS 터널로 카페24 테스트 설치 (Windows)

개발 단계에서는 상시 배포를 하지 않는다(비용 0원). 앱은 내 PC에서 띄우고, 카페24가 요구하는 HTTPS 주소는 ngrok 무료 터널로 만든다. Railway 배포는 개발이 끝난 뒤 데모용으로 다시 정한다([DEPLOY.md](DEPLOY.md)).

## 왜 ngrok인가 (Redirect URI 고정)

카페24 개발자센터에 넣는 App URL과 Redirect URI는 HTTPS여야 하고 IP 주소는 안 된다. 실행할 때마다 주소가 바뀌면 매번 개발자센터를 고쳐야 한다.

| 방법 | 무료 고정 주소 | 근거 |
|---|---|---|
| **ngrok 무료 플랜** | **된다.** 계정마다 dev 도메인 1개가 자동으로 주어지고, 에이전트를 다시 켜도 바뀌지 않는다 | [Free plan limits](https://ngrok.com/docs/pricing-limits/free-plan-limits), [Domains](https://ngrok.com/docs/universal-gateway/domains) |
| Cloudflare Quick Tunnel(`trycloudflare.com`) | 안 된다. 실행할 때마다 임의 주소가 생기고, 테스트·개발 전용이다 | [Quick Tunnels](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/do-more-with-tunnels/trycloudflare/) |
| Cloudflare Named Tunnel | 고정되지만 Cloudflare에 연결한 내 도메인이 있어야 한다(도메인 비용) | 같은 문서 |

그래서 ngrok을 쓴다. 무료 플랜 한도는 HTTP 요청 월 20,000건, 전송량 월 1GB로, 테스트 설치에는 충분하다. 넘으면 다음 달까지 막힌다.

## 0. 준비물 (한 번만)

1. **JDK 21**: `java -version`이 21로 나오면 된다. Gradle 래퍼가 툴체인을 맞춘다.
2. **Docker Desktop**: 로컬 TiDB와 통합 테스트에 쓴다. 개인 사용은 무료.
3. **ngrok**
   1. [ngrok.com](https://ngrok.com)에 가입한다(무료).
   2. 설치: [Windows 다운로드 페이지](https://ngrok.com/downloads/windows)에서 Microsoft Store 판이나 zip을 받는다. zip이면 `ngrok.exe`를 `C:\tools\ngrok\` 같은 곳에 두고 그 폴더를 PATH에 넣는다.
   3. 대시보드의 Your Authtoken 값을 넣는다.
      ```powershell
      ngrok config add-authtoken "<YOUR_AUTHTOKEN>"
      ```
   4. 대시보드 Domains(https://dashboard.ngrok.com/domains)에서 내 dev 도메인을 확인한다. `xxxx.ngrok-free.app` 또는 `xxxx.ngrok-free.dev` 형식이다. 아래에서는 `<도메인>`으로 쓴다.

## 1. DB 띄우기 (로컬 TiDB)

운영·통합 테스트와 같은 TiDB를 Docker로 띄운다. 처음 한 번만 `run`, 이후에는 `start`.

```powershell
docker run -d --name cafe24-tidb -p 4000:4000 pingcap/tidb:v8.5.4
# 다음부터
docker start cafe24-tidb
```

데이터는 `docker rm`으로 컨테이너를 지우기 전까지 남는다. 지우면 테스트몰에서 앱을 다시 설치하면 된다. TiDB Cloud Starter(무료)를 쓰려면 `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`만 바꾼다.

## 2. 환경변수 (PowerShell)

암호화 키는 처음 한 번 만들어 보관한다(openssl 없이 PowerShell로). 키를 바꾸면 저장된 토큰을 못 읽으니 앱을 다시 설치해야 한다.

```powershell
$b = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
[Convert]::ToBase64String($b)
```

프로젝트 폴더에 `local.ps1`을 만들어 값을 넣는다. **비밀값이 들어가므로 커밋하지 않는다**(`.gitignore`에 들어 있다).

```powershell
# local.ps1  (실행: . .\local.ps1  ← 앞의 점과 공백까지)
$env:SPRING_PROFILES_ACTIVE  = "tunnel"
$env:DB_URL                  = "jdbc:mysql://localhost:4000/cafe24_review?createDatabaseIfNotExist=true"
$env:DB_USERNAME             = "root"
$env:DB_PASSWORD             = ""
$env:TOKEN_ENCRYPTION_KEY    = "<위에서 만든 키>"
$env:CAFE24_CLIENT_ID        = "<개발자센터 Client ID>"
$env:CAFE24_CLIENT_SECRET    = "<개발자센터 Client Secret>"
$env:CAFE24_REDIRECT_URI     = "https://<도메인>/cafe24/oauth/callback"
# 적립금 권한은 개발자센터 권한 추가 목록에 없다. 적립금을 뺀 목록으로 실행한다
$env:CAFE24_SCOPES           = "mall.read_store,mall.read_order,mall.read_community,mall.write_community,mall.read_application,mall.write_application"
```

- `tunnel` 프로필은 세션 쿠키를 `Secure`, `SameSite=None`으로 둔다. 터널이 https로 받고 `forward-headers-strategy: framework`가 https 스킴을 그대로 넘겨 준다.
- 실행 서명 방식은 확정돼서(README 참고) `CAFE24_LAUNCH_HMAC_MODE`는 넣지 않는다(기본 ENFORCE). 서명 문제를 진단할 때만 잠깐 `REPORT_ONLY`로 둔다. `tunnel`은 prod가 아니라서 이때 `ALLOW_INSECURE_LAUNCH`가 필요 없다.
- 개발자센터 앱 등록 전이라 Client ID/Secret이 없으면 `pending`으로 두고 먼저 띄워도 된다.

## 3. 실행 (터미널 2개)

```powershell
# 터미널 1: 앱
cd C:\path\to\cafe24-review-app
. .\local.ps1
.\gradlew.bat bootRun
```

```powershell
# 터미널 2: 터널. 주소를 안 적으면 내 dev 도메인으로 열린다
ngrok http 8080
```

ngrok 화면의 `Forwarding` 줄이 `https://<도메인> -> http://localhost:8080`이면 된다. 확인: 브라우저에서 `https://<도메인>/actuator/health` → `{"status":"UP"}`.

### ngrok 경고 페이지 먼저 넘기기

무료 플랜은 브라우저 GET 요청에 경고 페이지(interstitial)를 한 번 띄운다. Visit를 누르면 그 브라우저에 쿠키가 생겨 7일간 다시 안 나온다([Free plan limits](https://ngrok.com/docs/pricing-limits/free-plan-limits)).

카페24 실행(App URL)과 콜백(Redirect URI)도 브라우저 GET이라 같은 경고에 걸린다. 콜백의 인가 코드는 1분만 유효하므로, **테스트 실행 전에 카페24 관리자를 열 브라우저에서 `https://<도메인>/actuator/health`를 한 번 열고 Visit를 눌러 둔다.** 앱이 카페24 관리자 안(iframe)에서 열리면서 경고가 다시 보이면 브라우저가 서드파티 쿠키를 막는 경우다(미확인). 그때는 경고 페이지의 Visit를 누르고 진행한다.

## 4. 개발자센터 앱 등록 (테스트 설치용, 처음 한 번)

[카페24 개발자센터](https://developers.cafe24.com)에 로그인해서 진행한다. 개발사 등록(약관 동의 포함)과 앱 생성은 본인이 한다.

1. **개발사 등록**: 약관 동의 → 정보 입력 → 완료.
2. **앱 만들기**: Apps > App 관리 > ADD PRODUCT. App 유형은 **Web Application**(나중에 못 바꾼다). 관리 상품명은 앞 20바이트만 쇼핑몰 로그에 보인다.
3. **STEP 1 개발정보관리**
   - App URL: `https://<도메인>/cafe24/launch`
   - Redirect URI(s): `https://<도메인>/cafe24/oauth/callback`
   - 권한: `application.yml`의 `cafe24.scopes`와 같은 것을 켠다. 켠 권한만 토큰 scope로 요청할 수 있다.
4. **인증정보**: 같은 화면의 Client ID, Client Secret을 `local.ps1`에 넣고 앱을 다시 띄운다.
5. 도메인이 `xxxx.ngrok-free.app`처럼 서브도메인이라 입력이 거절되면 그 안내 문구를 그대로 알려 준다(공식 문서에 서브도메인 관련 문구가 있어 미확인으로 둔다).

앱은 하나만 만든다. 쇼핑몰마다 앱을 따로 등록하면 판매 정지 대상이다. 심사 전 앱은 쇼핑몰 5곳까지 설치된다.

## 5. 테스트몰 설치

1. 3번처럼 앱과 ngrok을 켜고, 경고 페이지를 넘겨 둔다.
2. 개발자센터 STEP 1 개발정보관리 화면 오른쪽 위 **테스트 실행** → 쇼핑몰 ID 입력 → 쇼핑몰 관리자 로그인 → 설치 동의.
3. 앱 화면(`/app`)이 뜨면 설치 성공. 이후 쇼핑몰관리자 > 앱 > 마이앱에서 다시 열 수 있다.
4. 터미널 1 로그에서 INFO `launch verified ... matched_schemes=[...]`를 본다. 지금까지는 `received-order/raw/base64`와 `sorted/raw/base64`가 함께 찍혔다(카페24가 키 순서로 보내서 두 순서가 같다). 둘 중 하나만 찍히는 실행이 나오면 README의 서명 방식 항목을 그 순서로 정리한다. 로그의 hmac 값, user_id, user_name은 남지 않는다.
5. 실행이 403이면 `local.ps1`에 `$env:CAFE24_LAUNCH_HMAC_MODE = "REPORT_ONLY"`를 잠깐 넣고 WARN `launch verification mismatch ... matched_schemes=[...]`로 원인을 본 뒤 줄을 지운다.

운영 중인 쇼핑몰에서는 테스트하지 않는다. 테스트가 끝나면 테스트몰에서 앱을 삭제한다(카페24 권고).

## 주소가 바뀌었을 때

ngrok dev 도메인은 계정에 묶여 있어 보통 바뀌지 않는다. ngrok 계정을 새로 만들었거나, 다른 터널(Cloudflare Quick Tunnel 등)을 쓰게 되어 주소가 바뀌면 다음 세 곳을 같이 고친다.

1. 개발자센터 > App 관리 > 내 앱 > **STEP 1 개발정보관리**에서 App URL과 Redirect URI(s)를 새 주소로 바꾸고 저장한다.
2. `local.ps1`의 `CAFE24_REDIRECT_URI`를 새 주소로 바꾸고 앱을 다시 띄운다. 개발자센터 값과 한 글자라도 다르면 콜백에서 토큰 교환이 실패한다.
3. 이미 설치된 테스트몰은 마이앱에서 앱을 다시 실행한다. 재인증이 필요하다고 나오면 재연결 화면(`/app/reconnect`)에서 다시 연결한다.

## 자주 막히는 곳

| 증상 | 원인 |
|---|---|
| 기동 시 `TOKEN_ENCRYPTION_KEY must be 32 bytes` | 키가 비었거나 32바이트 Base64가 아님. 2번 명령으로 다시 만든다 |
| 콜백에서 토큰 교환 실패 | `CAFE24_REDIRECT_URI`와 개발자센터 Redirect URI 불일치, 또는 경고 페이지에서 1분을 넘김 |
| ngrok `ERR_NGROK_727` | 무료 월 요청 한도(20,000건) 초과. 다음 달까지 기다린다 |
| `docker: ... port is already allocated` | 4000 포트를 다른 프로그램이 쓰는 중. `-p 4001:4000`으로 띄우고 `DB_URL` 포트를 4001로 |
