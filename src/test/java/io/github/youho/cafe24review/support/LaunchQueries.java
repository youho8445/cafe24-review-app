package io.github.youho.cafe24review.support;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** 확정된 방식(인코딩 원문, HMAC-SHA256, Base64, 10자리 초)으로 서명한 실행 쿼리를 만든다. 파라미터는 키 순서다. */
public final class LaunchQueries {

  private LaunchQueries() {}

  public static String signed(String mallId, Instant at, String secret) {
    String unsigned =
        "is_multi_shop=F&lang=ko_KR&mall_id="
            + mallId
            + "&shop_no=1&timestamp="
            + at.getEpochSecond()
            + "&user_id="
            + mallId
            + "&user_name=%ED%85%8C%EC%8A%A4%ED%8A%B8&user_type=P";
    return unsigned + "&hmac=" + urlEncode(hmac(unsigned, secret));
  }

  public static String hmac(String data, String secret) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return Base64.getEncoder().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private static String urlEncode(String value) {
    return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
