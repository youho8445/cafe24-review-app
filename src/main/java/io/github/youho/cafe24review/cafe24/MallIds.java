package io.github.youho.cafe24review.cafe24;

import java.util.regex.Pattern;

/**
 * mall_id 검증.
 *
 * <p>mall_id는 호스트 이름({mall_id}.cafe24api.com)에 그대로 들어간다. 검증 없이 쓰면 "evil.com/x?" 같은 값으로 토큰 요청이 다른
 * 호스트로 나갈 수 있으므로(SSRF, Client Secret 유출), 외부에서 받은 mall_id는 반드시 여기를 거친다.
 */
public final class MallIds {

  private static final Pattern MALL_ID = Pattern.compile("^[a-z0-9][a-z0-9-]{1,49}$");

  private MallIds() {}

  public static String require(String mallId) {
    if (mallId == null || !MALL_ID.matcher(mallId).matches()) {
      throw new IllegalArgumentException("invalid mall_id");
    }
    return mallId;
  }
}
