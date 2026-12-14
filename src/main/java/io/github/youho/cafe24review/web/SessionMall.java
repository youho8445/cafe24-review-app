package io.github.youho.cafe24review.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Optional;

/**
 * 세션에 묶인 mall_id. 앱 실행 hmac 검증이나 OAuth state 확인을 통과한 경우에만 넣는다. 화면은 쿼리 파라미터의 mall_id를 절대 믿지 않고 여기서만
 * 읽는다.
 */
public final class SessionMall {

  static final String KEY = "verifiedMallId";

  private SessionMall() {}

  public static void bind(HttpServletRequest request, String mallId) {
    request.getSession(true);
    request.changeSessionId(); // 세션 고정 공격 방지
    request.getSession().setAttribute(KEY, mallId);
  }

  public static Optional<String> current(HttpServletRequest request) {
    HttpSession session = request.getSession(false);
    return session == null
        ? Optional.empty()
        : Optional.ofNullable((String) session.getAttribute(KEY));
  }
}
