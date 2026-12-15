package io.github.youho.cafe24review.cafe24;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.youho.cafe24review.config.Cafe24Properties.HmacMode;
import io.github.youho.cafe24review.support.LaunchQueries;
import io.github.youho.cafe24review.support.MutableClock;
import io.github.youho.cafe24review.support.TestProps;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 서명 방식은 테스트몰 실제 실행 요청으로 확인했다(2026-12-15). 실제 쿼리 원문은 비밀값이 섞여 있어 고정 케이스로 넣지 않는다. */
@DisplayName("앱 실행 hmac·timestamp 검증")
class LaunchHmacVerifierTest {

  private static final Instant NOW = Instant.parse("2026-12-14T06:00:00Z");
  private final MutableClock clock = new MutableClock(NOW);

  private LaunchHmacVerifier verifier(HmacMode mode) {
    return new LaunchHmacVerifier(TestProps.cafe24(mode), clock);
  }

  @Test
  void 올바른_서명이면_mall_id를_돌려준다() {
    String query = LaunchQueries.signed("myshop", NOW, TestProps.CLIENT_SECRET);
    assertThat(verifier(HmacMode.ENFORCE).verify(query).mallId()).isEqualTo("myshop");
  }

  @Test
  void mall_id를_바꾸면_거부한다() {
    String query =
        LaunchQueries.signed("myshop", NOW, TestProps.CLIENT_SECRET)
            .replace("mall_id=myshop", "mall_id=othershop");
    assertThatThrownBy(() -> verifier(HmacMode.ENFORCE).verify(query))
        .isInstanceOf(InvalidLaunchException.class);
  }

  @Test
  void 다른_secret으로_서명하면_거부한다() {
    String query = LaunchQueries.signed("myshop", NOW, "wrong-secret");
    assertThatThrownBy(() -> verifier(HmacMode.ENFORCE).verify(query))
        .isInstanceOf(InvalidLaunchException.class);
  }

  @Test
  void timestamp가_2시간을_넘으면_거부한다() {
    String query =
        LaunchQueries.signed("myshop", NOW.minus(Duration.ofHours(3)), TestProps.CLIENT_SECRET);
    assertThatThrownBy(() -> verifier(HmacMode.ENFORCE).verify(query))
        .isInstanceOf(InvalidLaunchException.class)
        .hasMessageContaining("timestamp");
  }

  @Test
  void mall_id_형식이_틀리면_서명과_무관하게_거부한다() {
    assertThatThrownBy(() ->
            verifier(HmacMode.REPORT_ONLY).verify("mall_id=evil.com%2Fx%3F&timestamp=1&hmac=x"))
        .isInstanceOf(InvalidLaunchException.class);
  }

  @Test
  void REPORT_ONLY는_불일치여도_통과시킨다() {
    String query = LaunchQueries.signed("myshop", NOW, "wrong-secret");
    assertThat(verifier(HmacMode.REPORT_ONLY).verify(query).mallId()).isEqualTo("myshop");
  }

  @Test
  void 서명_대상은_hmac만_뺀_원문이다() {
    assertThat(LaunchHmacVerifier.canonicalString("a=1&hmac=xyz&b=%EA%B0%80"))
        .isEqualTo("a=1&b=%EA%B0%80");
  }
}
