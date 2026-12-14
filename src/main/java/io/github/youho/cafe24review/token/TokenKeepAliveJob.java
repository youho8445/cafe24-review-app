package io.github.youho.cafe24review.token;

import io.github.youho.cafe24review.config.TokenProperties;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * refresh token은 2주 동안 쓰지 않으면 만료된다. 요청이 없던 몰도 끊기지 않도록 하루 한 번 만료가 가까운 몰만 갱신한다.
 *
 * <p>access token 갱신은 호출 시점에 만료가 가까우면 하므로(AccessTokenProvider), 2시간마다 전 몰을 갱신하는 스케줄러는 두지 않는다. 토큰 요청
 * 수를 몰당 하루 1회 수준으로 줄이기 위해서다.
 */
@Component
public class TokenKeepAliveJob {

  private static final Logger log = LoggerFactory.getLogger(TokenKeepAliveJob.class);

  private final MallTokenRepository repository;
  private final TokenRefresher refresher;
  private final TokenProperties props;
  private final Clock clock;

  public TokenKeepAliveJob(
      MallTokenRepository repository,
      TokenRefresher refresher,
      TokenProperties props,
      Clock clock) {
    this.repository = repository;
    this.refresher = refresher;
    this.props = props;
    this.clock = clock;
  }

  @Scheduled(cron = "${app.token.keep-alive-cron}", zone = "Asia/Seoul")
  public void run() {
    var mallIds =
        repository.findMallIdsWithRefreshExpiringBefore(
            clock.instant().plus(props.keepAliveThreshold()));
    for (String mallId : mallIds) {
      try {
        RefreshOutcome outcome = refresher.keepAlive(mallId);
        log.info("keep-alive mall_id={} outcome={}", mallId, outcome);
      } catch (RuntimeException e) {
        log.error("keep-alive failed mall_id={}", mallId, e);
      }
    }
  }
}
