package io.github.youho.cafe24review.token;

import io.github.youho.cafe24review.config.TokenProperties;
import java.time.Clock;
import org.springframework.stereotype.Service;

/** 쓸 수 있는 access token을 돌려준다. 만료가 가까우면 먼저 갱신한다. */
@Service
public class AccessTokenProvider {

  private final MallTokenRepository repository;
  private final TokenRefresher refresher;
  private final TokenCipher cipher;
  private final TokenProperties props;
  private final Clock clock;

  public AccessTokenProvider(
      MallTokenRepository repository,
      TokenRefresher refresher,
      TokenCipher cipher,
      TokenProperties props,
      Clock clock) {
    this.repository = repository;
    this.refresher = refresher;
    this.cipher = cipher;
    this.props = props;
    this.clock = clock;
  }

  public String accessToken(String mallId) {
    MallToken token = load(mallId);
    if (token.accessExpiresAt().isAfter(clock.instant().plus(props.refreshSkew()))) {
      return cipher.decrypt(token.accessTokenEnc(), mallId, TokenRefresher.ACCESS);
    }
    RefreshOutcome outcome = refresher.refreshIfExpiring(mallId);
    if (outcome == RefreshOutcome.REAUTH_REQUIRED) {
      throw new ReauthRequiredException(mallId);
    }
    MallToken current = load(mallId);
    if (!current.accessExpiresAt().isAfter(clock.instant())) {
      throw new TokenUnavailableException("access token expired and refresh " + outcome);
    }
    return cipher.decrypt(current.accessTokenEnc(), mallId, TokenRefresher.ACCESS);
  }

  private MallToken load(String mallId) {
    MallToken token =
        repository
            .find(mallId)
            .orElseThrow(() -> new TokenUnavailableException("no token for " + mallId));
    if (!token.isActive()) {
      throw new ReauthRequiredException(mallId);
    }
    return token;
  }
}
