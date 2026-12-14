package io.github.youho.cafe24review.cafe24;

import io.github.youho.cafe24review.config.Cafe24Properties;
import io.github.youho.cafe24review.config.Cafe24Properties.HmacMode;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * 앱 실행(App URL) 요청 검증.
 *
 * <p>카페24는 셀러가 관리자에서 앱을 열 때 App URL에 mall_id, user_id, timestamp, hmac 등을 붙여 보낸다. 이 값을 검증하지 않고
 * mall_id를 믿으면, 누구나 쿼리만 바꿔 다른 쇼핑몰의 설정·통계 화면을 열 수 있다.
 *
 * <p><b>미확정(UNCONFIRMED)</b>: 서명 대상 문자열 명세를 카페24 공식 문서에서 확인하지 못했다. 지금 구현은 2차 자료 방식이다.
 *
 * <ul>
 *   <li>키: Client Secret, 알고리즘: HMAC-SHA256, 인코딩: Base64
 *   <li>서명 대상: 받은 쿼리 문자열에서 hmac 파라미터만 뺀 나머지를 받은 순서·인코딩 그대로 &amp;로 이은 값 (추정)
 *   <li>timestamp 허용 오차: ±2시간, 단위는 초로 보고 13자리면 밀리초로 처리 (추정)
 * </ul>
 *
 * <p>테스트몰 실행 쿼리 원문을 받으면 {@link #canonicalString(String)}과 timestamp 단위를 확정하고, 이 주석과
 * LaunchHmacVerifierTest의 "미확정" 표시를 정리한다. 확정 전 테스트몰에서는 cafe24.launch.hmac-mode=REPORT_ONLY로 두면 불일치를
 * 로그로 남기고 통과시킨다. 운영에서는 반드시 ENFORCE.
 */
@Component
public class LaunchHmacVerifier {

  private static final Logger log = LoggerFactory.getLogger(LaunchHmacVerifier.class);

  private final Cafe24Properties props;
  private final Clock clock;

  public LaunchHmacVerifier(Cafe24Properties props, Clock clock) {
    this.props = props;
    this.clock = clock;
  }

  public LaunchParams verify(String rawQuery) {
    if (rawQuery == null || rawQuery.isBlank()) {
      throw new InvalidLaunchException("empty launch query");
    }
    Map<String, String> params = parse(rawQuery);
    String mallId;
    try {
      mallId = MallIds.require(params.get("mall_id"));
    } catch (IllegalArgumentException e) {
      throw new InvalidLaunchException("invalid mall_id");
    }

    String received = params.get("hmac");
    String expected = sign(canonicalString(rawQuery));
    boolean hmacOk =
        received != null
            && MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                received.getBytes(StandardCharsets.UTF_8));
    boolean timeOk = timestampWithinTolerance(params.get("timestamp"));

    if (!hmacOk || !timeOk) {
      if (props.launch().hmacMode() == HmacMode.REPORT_ONLY) {
        // 서명 방식 확정용 로그. Client Secret은 남기지 않는다.
        log.warn(
            "launch verification mismatch (REPORT_ONLY) mall_id={} hmacOk={} timeOk={}"
                + " canonical=[{}] expected={} received={}",
            mallId,
            hmacOk,
            timeOk,
            canonicalString(rawQuery),
            expected,
            received);
      } else {
        throw new InvalidLaunchException(hmacOk ? "timestamp out of range" : "hmac mismatch");
      }
    }
    return new LaunchParams(mallId, params.get("user_id"), params.get("shop_no"));
  }

  /** 미확정: 서명 대상 문자열. hmac 파라미터만 빼고 받은 순서·인코딩 그대로 이어 붙인다. */
  static String canonicalString(String rawQuery) {
    List<String> kept = new ArrayList<>();
    for (String pair : rawQuery.split("&")) {
      if (pair.isEmpty() || pair.startsWith("hmac=") || pair.equals("hmac")) {
        continue;
      }
      kept.add(pair);
    }
    return String.join("&", kept);
  }

  String sign(String canonical) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(
          new SecretKeySpec(props.clientSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      byte[] digest = mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder().encodeToString(digest);
    } catch (NoSuchAlgorithmException | InvalidKeyException e) {
      throw new IllegalStateException(e);
    }
  }

  /** 미확정: timestamp 단위. 10자리는 초, 13자리는 밀리초로 본다. */
  private boolean timestampWithinTolerance(String timestamp) {
    if (timestamp == null || !timestamp.matches("\\d{10}|\\d{13}")) {
      return false;
    }
    long value = Long.parseLong(timestamp);
    Instant sent =
        timestamp.length() == 13 ? Instant.ofEpochMilli(value) : Instant.ofEpochSecond(value);
    Duration skew = Duration.between(sent, clock.instant()).abs();
    return skew.compareTo(props.launch().timestampTolerance()) <= 0;
  }

  private static Map<String, String> parse(String rawQuery) {
    Map<String, String> params = new LinkedHashMap<>();
    for (String pair : rawQuery.split("&")) {
      if (pair.isEmpty()) {
        continue;
      }
      int eq = pair.indexOf('=');
      String key = eq < 0 ? pair : pair.substring(0, eq);
      String value = eq < 0 ? "" : pair.substring(eq + 1);
      params.putIfAbsent(
          URLDecoder.decode(key, StandardCharsets.UTF_8),
          URLDecoder.decode(value, StandardCharsets.UTF_8));
    }
    return params;
  }
}
