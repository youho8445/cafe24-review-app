package io.github.youho.cafe24review.web;

import io.github.youho.cafe24review.cafe24.Cafe24OAuthException;
import io.github.youho.cafe24review.cafe24.InvalidGrantException;
import io.github.youho.cafe24review.cafe24.InvalidLaunchException;
import io.github.youho.cafe24review.token.ReauthRequiredException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

@ControllerAdvice
public class WebExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(WebExceptionHandler.class);

  @ExceptionHandler(InvalidLaunchException.class)
  @ResponseStatus(HttpStatus.FORBIDDEN)
  public String invalidLaunch(InvalidLaunchException e) {
    log.warn("launch rejected: {}", e.getMessage());
    return "error/forbidden";
  }

  @ExceptionHandler(ReauthRequiredException.class)
  public String reauth() {
    return "redirect:/app/reconnect";
  }

  @ExceptionHandler({InvalidGrantException.class, Cafe24OAuthException.class})
  @ResponseStatus(HttpStatus.BAD_GATEWAY)
  public String oauthFailed(RuntimeException e, Model model) {
    log.warn("cafe24 oauth failed: {}", e.getMessage());
    model.addAttribute("message", "카페24와 연결하지 못했어요. 잠시 뒤 앱을 다시 열어 주세요.");
    return "error/install";
  }
}
