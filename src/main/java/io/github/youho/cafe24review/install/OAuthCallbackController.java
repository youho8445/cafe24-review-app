package io.github.youho.cafe24review.install;

import io.github.youho.cafe24review.web.SessionMall;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** 개발자센터에 등록하는 Redirect URI. */
@Controller
public class OAuthCallbackController {

  private final OAuthStateService stateService;
  private final InstallService installService;

  public OAuthCallbackController(OAuthStateService stateService, InstallService installService) {
    this.stateService = stateService;
    this.installService = installService;
  }

  @GetMapping("/cafe24/oauth/callback")
  public String callback(
      @RequestParam(required = false) String code,
      @RequestParam(required = false) String state,
      @RequestParam(required = false) String error,
      HttpServletRequest request,
      HttpServletResponse response,
      Model model) {
    Optional<String> mallId = stateService.consume(state);
    if (mallId.isEmpty()) {
      response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
      model.addAttribute("message", "연결 요청이 만료됐거나 올바르지 않아요. 카페24 관리자에서 앱을 다시 열어 주세요.");
      return "error/install";
    }
    if (error != null || code == null || code.isBlank()) {
      response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
      model.addAttribute("message", "카페24 권한 동의가 끝나지 않았어요. 앱을 다시 열어 동의해 주세요.");
      return "error/install";
    }
    installService.complete(mallId.get(), code);
    SessionMall.bind(request, mallId.get());
    return "redirect:/app";
  }
}
