package io.github.youho.cafe24review.web;

import io.github.youho.cafe24review.cafe24.Cafe24Urls;
import io.github.youho.cafe24review.install.OAuthStateService;
import io.github.youho.cafe24review.token.MallToken;
import io.github.youho.cafe24review.token.MallTokenRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;

/** 셀러 화면. mall_id는 세션에서만 읽는다. */
@Controller
public class AppController {

  private final MallTokenRepository repository;
  private final OAuthStateService stateService;
  private final Cafe24Urls urls;

  public AppController(
      MallTokenRepository repository, OAuthStateService stateService, Cafe24Urls urls) {
    this.repository = repository;
    this.stateService = stateService;
    this.urls = urls;
  }

  @GetMapping("/app")
  public String dashboard(HttpServletRequest request, HttpServletResponse response, Model model) {
    Optional<String> mallId = SessionMall.current(request);
    if (mallId.isEmpty()) {
      return noSession(response);
    }
    Optional<MallToken> token = repository.find(mallId.get());
    if (token.isEmpty() || !token.get().isActive()) {
      return "redirect:/app/reconnect";
    }
    model.addAttribute("mallId", mallId.get());
    model.addAttribute("token", token.get());
    return "app/dashboard";
  }

  /** REAUTH_REQUIRED 몰의 재연결 안내. */
  @GetMapping("/app/reconnect")
  public String reconnect(HttpServletRequest request, HttpServletResponse response, Model model) {
    Optional<String> mallId = SessionMall.current(request);
    if (mallId.isEmpty()) {
      return noSession(response);
    }
    Optional<MallToken> token = repository.find(mallId.get());
    if (token.isPresent() && token.get().isActive()) {
      return "redirect:/app";
    }
    model.addAttribute("mallId", mallId.get());
    model.addAttribute("installed", token.isPresent());
    return "app/reconnect";
  }

  @PostMapping("/app/reconnect")
  public String startReconnect(HttpServletRequest request, HttpServletResponse response) {
    Optional<String> mallId = SessionMall.current(request);
    if (mallId.isEmpty()) {
      return noSession(response);
    }
    return "redirect:" + urls.authorize(mallId.get(), stateService.issue(mallId.get()));
  }

  private static String noSession(HttpServletResponse response) {
    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    return "error/no-session";
  }
}
