package io.github.youho.cafe24review.install;

import io.github.youho.cafe24review.config.Cafe24Properties;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * OAuth state(CSRF 방지). 세션 쿠키에 기대지 않고 DB에 1회용으로 저장한다. 카페24 관리자에서 앱 창이 어떻게 열리든 콜백에서 확인할 수 있게 하기
 * 위해서다.
 */
@Service
public class OAuthStateService {

  private final JdbcClient jdbc;
  private final Cafe24Properties props;
  private final Clock clock;
  private final SecureRandom random = new SecureRandom();

  public OAuthStateService(JdbcClient jdbc, Cafe24Properties props, Clock clock) {
    this.jdbc = jdbc;
    this.props = props;
    this.clock = clock;
  }

  public String issue(String mallId) {
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    Instant now = clock.instant();
    jdbc.sql("INSERT INTO oauth_state (state, mall_id, created_at, expires_at) VALUES (?, ?, ?, ?)")
        .params(state, mallId, utc(now), utc(now.plus(props.stateTtl())))
        .update();
    return state;
  }

  /** state를 소비하고 그 state를 발급받은 mall_id를 돌려준다. 만료·재사용·위조면 empty. */
  @Transactional
  public Optional<String> consume(String state) {
    if (state == null || state.isBlank() || state.length() > 64) {
      return Optional.empty();
    }
    LocalDateTime now = utc(clock.instant());
    int updated =
        jdbc.sql(
                """
                UPDATE oauth_state SET consumed_at = ?
                WHERE state = ? AND consumed_at IS NULL AND expires_at > ?
                """)
            .params(now, state, now)
            .update();
    if (updated != 1) {
      return Optional.empty();
    }
    return jdbc.sql("SELECT mall_id FROM oauth_state WHERE state = ?")
        .param(state)
        .query(String.class)
        .optional();
  }

  private static LocalDateTime utc(Instant instant) {
    return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
  }
}
