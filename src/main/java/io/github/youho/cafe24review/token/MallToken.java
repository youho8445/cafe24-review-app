package io.github.youho.cafe24review.token;

import java.time.Instant;

/** mall_token 행. 토큰은 암호문 그대로 들고 다니고, 쓰는 순간에만 복호화한다. */
public record MallToken(
    String mallId,
    String accessTokenEnc,
    String refreshTokenEnc,
    Instant accessExpiresAt,
    Instant refreshExpiresAt,
    String scopes,
    MallTokenStatus status,
    String statusReason,
    Instant refreshWindowStartedAt,
    int refreshCountInWindow,
    Instant updatedAt) {

  public boolean isActive() {
    return status == MallTokenStatus.ACTIVE;
  }
}
