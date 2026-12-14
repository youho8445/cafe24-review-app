# 카페24 앱 심사 요청 체크리스트

심사 요청 버튼을 누르기 전에 전부 확인한다. 항목 근거는 기획서의 "무료 출시 기준"과 4주차 일정.

## 보안

- [ ] **HMAC 모드 ENFORCE 확인**
  - Railway 변수에 `CAFE24_LAUNCH_HMAC_MODE`가 없거나 `ENFORCE`다.
  - Railway 변수에 `ALLOW_INSECURE_LAUNCH`가 없다.
  - 최근 배포의 기동 로그에 `LAUNCH HMAC VERIFICATION IS OFF` 경고 배너가 없다.
  - 서명을 일부러 틀린 실행 URL을 열면 403이 난다.
- [ ] 실행 서명 방식이 확정됐다(README의 "미확정" 항목 정리, LaunchHmacVerifier 주석 정리).
- [ ] `TOKEN_ENCRYPTION_KEY`가 운영 전용 값이고 저장소·로그에 없다.

## 기능

- [ ] 테스트 설치(앱당 쇼핑몰 계정 5개까지)로 설치 → 실행 → 재연결 흐름을 끝까지 확인했다.
- [ ] 권한(scope) 이름을 개발자센터 권한 목록과 대조했고, 동의 화면에 필요한 권한만 나온다.
- [ ] main의 마지막 커밋이 CI를 통과했고 Railway에 그 커밋이 배포돼 있다.

## 등록 정보

- [ ] 기본정보: 이름, App URL(`/cafe24/launch`), Redirect URI(`/cafe24/oauth/callback`), 사용권한, 인증정보.
- [ ] 판매정보: 노출정보, 상세설명, 결제정보(무료 설정 가능 여부는 미확인), 상품정보제공고시.
- [ ] 개인정보처리방침 페이지가 공개돼 있다.
