package io.github.youho.cafe24review.cafe24;

import io.github.youho.cafe24review.token.AccessTokenProvider;
import io.github.youho.cafe24review.token.MallTokenRepository;
import io.github.youho.cafe24review.token.ReauthRequiredException;
import io.github.youho.cafe24review.token.RefreshOutcome;
import io.github.youho.cafe24review.token.TokenRefresher;
import io.github.youho.cafe24review.token.TokenUnavailableException;
import java.time.Clock;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Admin API 호출. 401이면 한 번만 갱신 후 재시도하고, 그래도 401이면 REAUTH_REQUIRED로 바꾼다.
 *
 * <p>호출 한도(Leaky Bucket 40, 초당 2건 배출, access token당 10분 3,000건)는 2주차에 쇼핑몰별 버킷으로 붙인다.
 */
@Component
public class Cafe24AdminApi {

  private final RestClient restClient;
  private final Cafe24Urls urls;
  private final AccessTokenProvider tokens;
  private final TokenRefresher refresher;
  private final MallTokenRepository repository;
  private final Clock clock;

  public Cafe24AdminApi(
      RestClient cafe24RestClient,
      Cafe24Urls urls,
      AccessTokenProvider tokens,
      TokenRefresher refresher,
      MallTokenRepository repository,
      Clock clock) {
    this.restClient = cafe24RestClient;
    this.urls = urls;
    this.tokens = tokens;
    this.refresher = refresher;
    this.repository = repository;
    this.clock = clock;
  }

  public <T> T get(String mallId, String path, Class<T> type) {
    String accessToken = tokens.accessToken(mallId);
    try {
      return call(mallId, path, type, accessToken);
    } catch (HttpClientErrorException.Unauthorized first) {
      RefreshOutcome outcome = refresher.refreshIfStillCurrent(mallId, accessToken);
      if (outcome == RefreshOutcome.REAUTH_REQUIRED) {
        throw new ReauthRequiredException(mallId);
      }
      if (outcome == RefreshOutcome.DEFERRED) {
        // 갱신 상한에 걸렸을 뿐 토큰이 죽은 건 아니다. 같은 토큰으로 재시도하면 401이 나서 재인증으로 잘못 표시된다.
        throw new TokenUnavailableException("refresh deferred by app cap: " + mallId);
      }
      String retryToken = tokens.accessToken(mallId);
      try {
        return call(mallId, path, type, retryToken);
      } catch (HttpClientErrorException.Unauthorized second) {
        repository.markReauthRequired(mallId, "401 after refresh", clock.instant());
        throw new ReauthRequiredException(mallId);
      }
    }
  }

  private <T> T call(String mallId, String path, Class<T> type, String accessToken) {
    return restClient
        .get()
        .uri(urls.admin(mallId, path))
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
        .retrieve()
        .body(type);
  }
}
