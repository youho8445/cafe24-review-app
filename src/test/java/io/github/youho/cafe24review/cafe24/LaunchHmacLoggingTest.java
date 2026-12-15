package io.github.youho.cafe24review.cafe24;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.youho.cafe24review.config.Cafe24Properties.HmacMode;
import io.github.youho.cafe24review.support.LaunchQueries;
import io.github.youho.cafe24review.support.MutableClock;
import io.github.youho.cafe24review.support.TestProps;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

@DisplayName("실행 검증 로그에 비밀값·서명·개인정보가 남지 않는다")
class LaunchHmacLoggingTest {

  private static final Instant NOW = Instant.parse("2026-12-14T06:00:00Z");
  private final ListAppender<ILoggingEvent> appender = new ListAppender<>();
  private final Logger logger = (Logger) LoggerFactory.getLogger(LaunchHmacVerifier.class);
  private final LaunchHmacVerifier verifier =
      new LaunchHmacVerifier(TestProps.cafe24(HmacMode.REPORT_ONLY), new MutableClock(NOW));

  @BeforeEach
  void attach() {
    appender.start();
    logger.addAppender(appender);
  }

  @AfterEach
  void detach() {
    logger.detachAppender(appender);
  }

  @Test
  void 불일치_로그에서_secret_hmac_user_id_user_name을_가린다() {
    String query = LaunchQueries.signed("myshop", NOW, "wrong-secret");
    String receivedHmac = param(query, "hmac");

    verifier.verify(query);

    String logged = loggedText();
    assertThat(logged)
        .contains("mall_id=myshop", "hmac=***", "user_id=***", "user_name=***")
        .doesNotContain(TestProps.CLIENT_SECRET)
        .doesNotContain(receivedHmac)
        .doesNotContain(verifier.sign(LaunchHmacVerifier.canonicalString(query)))
        .doesNotContain("user_id=myshop")
        .doesNotContain("%ED%85%8C%EC%8A%A4%ED%8A%B8")
        .doesNotContain("테스트");
  }

  @Test
  void 서명은_맞고_시간만_틀리면_맞은_방식_이름을_남긴다() {
    String query =
        LaunchQueries.signed("myshop", NOW.minus(Duration.ofHours(3)), TestProps.CLIENT_SECRET);

    verifier.verify(query);

    assertThat(loggedText())
        .contains(
            "hmacOk=true", "timeOk=false", "received-order/raw/base64", "timestamp_digits=10");
  }

  @Test
  void 키_정렬_방식으로만_맞으면_통과시키고_정렬_후보만_찍는다() {
    String unsigned = "user_id=myshop&mall_id=myshop&timestamp=" + NOW.getEpochSecond();
    String sorted = "mall_id=myshop&timestamp=" + NOW.getEpochSecond() + "&user_id=myshop";
    String query =
        unsigned
            + "&hmac="
            + java.net.URLEncoder.encode(
                LaunchQueries.hmac(sorted, TestProps.CLIENT_SECRET), StandardCharsets.UTF_8);

    verifier.verify(query);

    assertThat(loggedText())
        .contains("launch verified")
        .contains("sorted/raw/base64")
        .doesNotContain("received-order/raw/base64")
        .doesNotContain("hmacOk=false");
  }

  @Test
  void 검증에_성공해도_맞은_방식_이름을_INFO로_남기고_서명_값은_남기지_않는다() {
    LaunchHmacVerifier enforcing =
        new LaunchHmacVerifier(TestProps.cafe24(HmacMode.ENFORCE), new MutableClock(NOW));
    String query = LaunchQueries.signed("myshop", NOW, TestProps.CLIENT_SECRET);
    String receivedHmac = param(query, "hmac");

    enforcing.verify(query);

    assertThat(appender.list)
        .anySatisfy(e -> {
          assertThat(e.getLevel()).isEqualTo(ch.qos.logback.classic.Level.INFO);
          assertThat(e.getFormattedMessage())
              .contains(
                  "launch verified",
                  "mall_id=myshop",
                  "timestamp_digits=10",
                  "received-order/raw/base64");
        });
    assertThat(loggedText())
        .doesNotContain(TestProps.CLIENT_SECRET)
        .doesNotContain(receivedHmac)
        .doesNotContain("user_id=myshop")
        .doesNotContain("테스트");
  }

  @Test
  void 파라미터가_이미_키_순서면_받은_순서와_정렬_후보가_함께_찍힌다() {
    LaunchHmacVerifier enforcing =
        new LaunchHmacVerifier(TestProps.cafe24(HmacMode.ENFORCE), new MutableClock(NOW));
    String query = LaunchQueries.signed("myshop", NOW, TestProps.CLIENT_SECRET);

    enforcing.verify(query);

    assertThat(loggedText()).contains("received-order/raw/base64", "sorted/raw/base64");
  }

  private String loggedText() {
    return appender.list.stream()
        .map(ILoggingEvent::getFormattedMessage)
        .collect(Collectors.joining("\n"));
  }

  private static String param(String query, String name) {
    return Arrays.stream(query.split("&"))
        .filter(p -> p.startsWith(name + "="))
        .map(p -> URLDecoder.decode(p.substring(name.length() + 1), StandardCharsets.UTF_8))
        .findFirst()
        .orElseThrow();
  }
}
