package io.github.youho.cafe24review.token;

public enum MallTokenStatus {
  /** 토큰이 유효하고 작업을 돌릴 수 있다. */
  ACTIVE,
  /** refresh token이 만료·폐기됐다. 셀러가 앱을 다시 열어 재연결해야 한다. */
  REAUTH_REQUIRED
}
