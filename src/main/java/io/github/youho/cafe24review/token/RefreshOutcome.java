package io.github.youho.cafe24review.token;

public enum RefreshOutcome {
  /** 이번 호출이 토큰을 갱신했다. */
  REFRESHED,
  /** 잠금을 얻고 보니 다른 작업이 이미 갱신해 두었다. 토큰 엔드포인트를 부르지 않았다. */
  ALREADY_FRESH,
  /** 앱 자체 갱신 상한에 걸려 미뤘다. */
  DEFERRED,
  /** refresh token이 무효다. 재연결이 필요하다. */
  REAUTH_REQUIRED
}
