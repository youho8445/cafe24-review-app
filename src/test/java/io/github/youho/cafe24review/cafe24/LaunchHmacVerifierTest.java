package io.github.youho.cafe24review.cafe24;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.youho.cafe24review.config.Cafe24Properties.HmacMode;
import io.github.youho.cafe24review.support.LaunchQueries;
import io.github.youho.cafe24review.support.MutableClock;
import io.github.youho.cafe24review.support.TestProps;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 인코딩 원문·Base64·10자리 초는 테스트몰 로그로 확정했다. 파라미터 순서는 구분할 수 없어 받은 순서와 키 정렬 둘 다 받는다. */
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

  @Test
  void 정렬_서명은_키로만_정렬하고_인코딩은_원문을_유지한다() {
    assertThat(LaunchHmacVerifier.sortedCanonicalString("c=3&hmac=xyz&a=%EA%B0%80&b=2"))
        .isEqualTo("a=%EA%B0%80&b=2&c=3");
  }

  /** 키 순서가 아닌 쿼리. 받은 순서와 정렬 순서가 다른 문자열이 된다. */
  private static String unsortedUnsigned() {
    return "user_id=myshop&timestamp="
        + NOW.getEpochSecond()
        + "&mall_id=myshop&user_name=%ED%85%8C%EC%8A%A4%ED%8A%B8&lang=ko_KR";
  }

  private static String withHmac(String unsigned, String hmac) {
    return unsigned + "&hmac=" + URLEncoder.encode(hmac, StandardCharsets.UTF_8);
  }

  @Test
  void 받은_순서로_서명했으면_정렬과_달라도_통과한다() {
    String unsigned = unsortedUnsigned();
    String query = withHmac(unsigned, LaunchQueries.hmac(unsigned, TestProps.CLIENT_SECRET));
    assertThat(verifier(HmacMode.ENFORCE).verify(query).mallId()).isEqualTo("myshop");
  }

  @Test
  void 키_정렬로_서명했으면_받은_순서와_달라도_통과한다() {
    String unsigned = unsortedUnsigned();
    String sorted = LaunchHmacVerifier.sortedCanonicalString(unsigned);
    assertThat(sorted).isNotEqualTo(unsigned);
    String query = withHmac(unsigned, LaunchQueries.hmac(sorted, TestProps.CLIENT_SECRET));
    assertThat(verifier(HmacMode.ENFORCE).verify(query).mallId()).isEqualTo("myshop");
  }

  @Test
  void 디코딩한_값으로_서명했으면_거부한다() {
    String unsigned = unsortedUnsigned();
    String decoded = java.net.URLDecoder.decode(unsigned, StandardCharsets.UTF_8);
    String query = withHmac(unsigned, LaunchQueries.hmac(decoded, TestProps.CLIENT_SECRET));
    assertThatThrownBy(() -> verifier(HmacMode.ENFORCE).verify(query))
        .isInstanceOf(InvalidLaunchException.class)
        .hasMessageContaining("hmac");
  }

  @Test
  void hex로_서명했으면_거부한다() throws Exception {
    String unsigned = unsortedUnsigned();
    Mac mac = Mac.getInstance("HmacSHA256");
    mac.init(
        new SecretKeySpec(TestProps.CLIENT_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
    String hex = HexFormat.of().formatHex(mac.doFinal(unsigned.getBytes(StandardCharsets.UTF_8)));
    assertThatThrownBy(() -> verifier(HmacMode.ENFORCE).verify(withHmac(unsigned, hex)))
        .isInstanceOf(InvalidLaunchException.class)
        .hasMessageContaining("hmac");
  }

  @Test
  void 밀리초_13자리_timestamp는_서명이_맞아도_거부한다() {
    String unsigned = "mall_id=myshop&timestamp=" + NOW.toEpochMilli() + "&user_id=myshop";
    String query = withHmac(unsigned, LaunchQueries.hmac(unsigned, TestProps.CLIENT_SECRET));
    assertThatThrownBy(() -> verifier(HmacMode.ENFORCE).verify(query))
        .isInstanceOf(InvalidLaunchException.class)
        .hasMessageContaining("timestamp");
  }
}
