package io.github.youho.cafe24review.cafe24;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 토큰 발급·갱신 응답.
 *
 * <p>expires_at, refresh_token_expires_at, issued_at은 시간대 표기가 없는 날짜 문자열이다. 시간대를 추측하지 않도록, 만료 시각을
 * 그대로 쓰지 않고 issued_at과의 차이(유효 기간)만 쓴다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TokenResponse(
    @JsonProperty("access_token") String accessToken,
    @JsonProperty("expires_at") LocalDateTime expiresAt,
    @JsonProperty("refresh_token") String refreshToken,
    @JsonProperty("refresh_token_expires_at") LocalDateTime refreshTokenExpiresAt,
    @JsonProperty("mall_id") String mallId,
    @JsonProperty("scopes") List<String> scopes,
    @JsonProperty("issued_at") LocalDateTime issuedAt) {

  public Duration accessTokenLifetime() {
    return Duration.between(issuedAt, expiresAt);
  }

  public Duration refreshTokenLifetime() {
    return Duration.between(issuedAt, refreshTokenExpiresAt);
  }
}
