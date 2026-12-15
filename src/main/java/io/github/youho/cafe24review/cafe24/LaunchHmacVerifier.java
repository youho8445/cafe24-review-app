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
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 * <p><b>확정(2026-12-15)</b>: 공식 문서에서 서명 대상 문자열 명세는 찾지 못했지만, 테스트몰 실제 실행 요청으로 아래 방식이 맞음을 확인했다.
 * REPORT_ONLY로 설치했을 때 불일치 로그가 없었고, ENFORCE로 바꾼 뒤에도 실행이 통과했다.
 *
 * <ul>
 *   <li>키: Client Secret, 알고리즘: HMAC-SHA256, 인코딩: Base64
 *   <li>서명 대상: 받은 쿼리 문자열에서 hmac 파라미터만 뺀 나머지를 받은 순서·인코딩 그대로 &amp;로 이은 값
 *   <li>timestamp 허용 오차: ±2시간. 실제 요청은 허용 범위 안이었다. 자릿수는 기록하지 않아 초(10자리)·밀리초(13자리)를 모두 받는다.
 * </ul>
 *
 * <p>cafe24.launch.hmac-mode=REPORT_ONLY는 카페24가 방식을 바꿨을 때의 진단용으로 남겨 둔다. 불일치를 로그로 남기고 통과시키며, 로그에는
 * 일치하는 후보 방식 이름과 가린 쿼리만 남는다. 운영에서는 반드시 ENFORCE이고, prod 프로필에서 REPORT_ONLY는 LaunchModeGuard가 막는다.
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
        // 서명 방식 확정용 로그. Client Secret, hmac 값(그 자체로 2시간 동안 유효한 서명), user_id·user_name은 남기지 않는다.
        // 대신 후보 서명 방식 중 무엇이 받은 hmac과 맞는지를 남겨, 원문 없이도 방식을 확정할 수 있게 한다.
        log.warn(
            "launch verification mismatch (REPORT_ONLY) mall_id={} hmacOk={} timeOk={}"
                + " timestamp_digits={} matched_schemes={} query=[{}]",
            mallId,
            hmacOk,
            timeOk,
            digits(params.get("timestamp")),
            matchingSchemes(rawQuery, received),
            redact(rawQuery));
      } else {
        throw new InvalidLaunchException(hmacOk ? "timestamp out of range" : "hmac mismatch");
      }
    }
    return new LaunchParams(mallId, params.get("user_id"), params.get("shop_no"));
  }

  /** 로그에 남겨도 되는 파라미터. 나머지 값은 가린다(키 이름과 순서는 남긴다). */
  private static final Set<String> LOGGABLE =
      Set.of("mall_id", "shop_no", "lang", "is_multi_shop", "user_type", "timestamp");

  /** 실행 쿼리를 로그용으로 가린다. hmac·user_id·user_name 등 허용 목록 밖의 값은 ***로 바꾼다. */
  static String redact(String rawQuery) {
    List<String> out = new ArrayList<>();
    for (String pair : rawQuery.split("&")) {
      if (pair.isEmpty()) {
        continue;
      }
      int eq = pair.indexOf('=');
      String key = eq < 0 ? pair : pair.substring(0, eq);
      String decodedKey = URLDecoder.decode(key, StandardCharsets.UTF_8);
      out.add(LOGGABLE.contains(decodedKey) ? pair : key + "=***");
    }
    return String.join("&", out);
  }

  /**
   * 진단용: 서명 방식 후보 중 받은 hmac과 일치하는 것. 값은 남기지 않고 후보 이름만 돌려준다.
   *
   * <p>후보: 받은 순서/키 정렬 × 원문 인코딩/디코딩 값 × Base64/hex.
   */
  List<String> matchingSchemes(String rawQuery, String received) {
    List<String> matched = new ArrayList<>();
    if (received == null || received.isEmpty()) {
      return matched;
    }
    Map<String, String> candidates = new LinkedHashMap<>();
    List<String> pairs = new ArrayList<>();
    for (String pair : rawQuery.split("&")) {
      if (!pair.isEmpty() && !pair.startsWith("hmac=") && !pair.equals("hmac")) {
        pairs.add(pair);
      }
    }
    List<String> sorted = new ArrayList<>(pairs);
    sorted.sort(Comparator.comparing(p -> p.indexOf('=') < 0 ? p : p.substring(0, p.indexOf('='))));
    candidates.put("received-order/raw", String.join("&", pairs));
    candidates.put("sorted/raw", String.join("&", sorted));
    candidates.put("received-order/decoded", decodeAll(pairs));
    candidates.put("sorted/decoded", decodeAll(sorted));
    for (var candidate : candidates.entrySet()) {
      byte[] digest = digest(candidate.getValue());
      if (constantTimeEquals(Base64.getEncoder().encodeToString(digest), received)) {
        matched.add(candidate.getKey() + "/base64");
      }
      if (constantTimeEquals(HexFormat.of().formatHex(digest), received.toLowerCase())) {
        matched.add(candidate.getKey() + "/hex");
      }
    }
    return matched;
  }

  private static String decodeAll(List<String> pairs) {
    List<String> decoded = new ArrayList<>();
    for (String pair : pairs) {
      decoded.add(URLDecoder.decode(pair, StandardCharsets.UTF_8));
    }
    return String.join("&", decoded);
  }

  private static boolean constantTimeEquals(String a, String b) {
    return MessageDigest.isEqual(
        a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
  }

  private static int digits(String timestamp) {
    return timestamp == null ? 0 : timestamp.length();
  }

  /** 서명 대상 문자열(테스트몰로 확인). hmac 파라미터만 빼고 받은 순서·인코딩 그대로 이어 붙인다. */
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
    return Base64.getEncoder().encodeToString(digest(canonical));
  }

  private byte[] digest(String canonical) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(
          new SecretKeySpec(props.clientSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException | InvalidKeyException e) {
      throw new IllegalStateException(e);
    }
  }

  /** timestamp 단위. 10자리는 초, 13자리는 밀리초로 본다(실측 자릿수는 기록하지 않아 둘 다 받는다). */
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
