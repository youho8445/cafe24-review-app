package io.github.youho.cafe24review.token;

import io.github.youho.cafe24review.cafe24.Cafe24OAuthClient;
import io.github.youho.cafe24review.cafe24.InvalidGrantException;
import io.github.youho.cafe24review.cafe24.TokenResponse;
import io.github.youho.cafe24review.config.TokenProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 토큰 갱신. 카페24 refresh token은 1회용이라(갱신하면 기존 토큰 폐기) 같은 몰을 두 작업이 동시에 갱신하면 한쪽이 무효 토큰을 저장해 연결이 끊긴다. 그래서:
 *
 * <ol>
 *   <li>몰 행을 SELECT … FOR UPDATE로 잠근다.
 *   <li>잠금 안에서 갱신이 아직 필요한지 다시 확인한다. 다른 작업이 먼저 갱신했으면 그 결과를 쓴다.
 *   <li>갱신 응답을 받으면 같은 트랜잭션에서 바로 저장·커밋한다.
 * </ol>
 *
 * <p>남는 위험: 갱신 응답을 받은 뒤 커밋 전에 프로세스가 죽으면 새 토큰은 유실되고 기존 토큰은 이미 폐기된 상태다. 이 경우 다음 갱신이 invalid_grant를 받아
 * REAUTH_REQUIRED로 바뀌고, 셀러 화면에 재연결 안내가 나온다.
 */
@Service
public class TokenRefresher {

  private static final Logger log = LoggerFactory.getLogger(TokenRefresher.class);

  static final String ACCESS = "access_token";
  static final String REFRESH = "refresh_token";

  private final MallTokenRepository repository;
  private final Cafe24OAuthClient oauthClient;
  private final TokenCipher cipher;
  private final TokenProperties props;
  private final Clock clock;

  public TokenRefresher(
      MallTokenRepository repository,
      Cafe24OAuthClient oauthClient,
      TokenCipher cipher,
      TokenProperties props,
      Clock clock) {
    this.repository = repository;
    this.oauthClient = oauthClient;
    this.cipher = cipher;
    this.props = props;
    this.clock = clock;
  }

  /** access token 만료가 refreshSkew 안으로 들어왔으면 갱신한다. */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public RefreshOutcome refreshIfExpiring(String mallId) {
    Instant deadline = clock.instant().plus(props.refreshSkew());
    return refreshIf(mallId, token -> token.accessExpiresAt().isBefore(deadline));
  }

  /** refresh token 만료가 keepAliveThreshold 안으로 들어왔으면 갱신한다(장기 미사용 몰). */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public RefreshOutcome keepAlive(String mallId) {
    Instant deadline = clock.instant().plus(props.keepAliveThreshold());
    return refreshIf(mallId, token -> token.refreshExpiresAt().isBefore(deadline));
  }

  /** API가 401을 돌려줬을 때. 저장된 access token이 아직 401을 받은 그 토큰이면 갱신하고, 이미 다른 작업이 바꿔 놨으면 갱신하지 않는다. */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public RefreshOutcome refreshIfStillCurrent(String mallId, String rejectedAccessToken) {
    return refreshIf(
        mallId,
        token ->
            rejectedAccessToken.equals(cipher.decrypt(token.accessTokenEnc(), mallId, ACCESS)));
  }

  private RefreshOutcome refreshIf(String mallId, Predicate<MallToken> stillNeeded) {
    MallToken token =
        repository
            .findForUpdate(mallId)
            .orElseThrow(() -> new TokenUnavailableException("no token for " + mallId));
    if (!token.isActive()) {
      return RefreshOutcome.REAUTH_REQUIRED;
    }
    if (!stillNeeded.test(token)) {
      return RefreshOutcome.ALREADY_FRESH;
    }

    Instant now = clock.instant();
    Instant windowStart = token.refreshWindowStartedAt();
    int count = token.refreshCountInWindow();
    if (windowStart == null || !now.isBefore(windowStart.plus(props.refreshWindow()))) {
      windowStart = now;
      count = 0;
    }
    if (count >= props.maxRefreshesPerWindow()) {
      log.warn(
          "token refresh deferred: app cap reached mall_id={} count={} window_started_at={}",
          mallId,
          count,
          windowStart);
      return RefreshOutcome.DEFERRED;
    }

    String refreshToken = cipher.decrypt(token.refreshTokenEnc(), mallId, REFRESH);
    TokenResponse response;
    try {
      response = oauthClient.refresh(mallId, refreshToken);
    } catch (InvalidGrantException e) {
      repository.markReauthRequired(mallId, "invalid_grant on refresh", now);
      log.warn("refresh token rejected, reauthorization required mall_id={}", mallId);
      return RefreshOutcome.REAUTH_REQUIRED;
    }

    repository.updateRefreshed(
        mallId,
        cipher.encrypt(response.accessToken(), mallId, ACCESS),
        cipher.encrypt(response.refreshToken(), mallId, REFRESH),
        now.plus(response.accessTokenLifetime()),
        now.plus(response.refreshTokenLifetime()),
        windowStart,
        count + 1,
        now);
    log.info("token refreshed mall_id={} count_in_window={}", mallId, count + 1);
    return RefreshOutcome.REFRESHED;
  }
}
