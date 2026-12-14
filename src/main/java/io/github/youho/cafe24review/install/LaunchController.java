package io.github.youho.cafe24review.install;

import io.github.youho.cafe24review.cafe24.Cafe24Urls;
import io.github.youho.cafe24review.cafe24.LaunchHmacVerifier;
import io.github.youho.cafe24review.cafe24.LaunchParams;
import io.github.youho.cafe24review.token.MallToken;
import io.github.youho.cafe24review.token.MallTokenRepository;
import io.github.youho.cafe24review.web.SessionMall;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** 개발자센터에 등록하는 App URL. 셀러가 카페24 관리자에서 앱을 열면 여기로 온다. */
@Controller
public class LaunchController {

  private final LaunchHmacVerifier verifier;
  private final MallTokenRepository repository;
  private final OAuthStateService stateService;
  private final Cafe24Urls urls;

  public LaunchController(
      LaunchHmacVerifier verifier,
      MallTokenRepository repository,
      OAuthStateService stateService,
      Cafe24Urls urls) {
    this.verifier = verifier;
    this.repository = repository;
    this.stateService = stateService;
    this.urls = urls;
  }

  @GetMapping("/cafe24/launch")
  public String launch(HttpServletRequest request) {
    LaunchParams launch = verifier.verify(request.getQueryString());
    String mallId = launch.mallId();
    SessionMall.bind(request, mallId);

    Optional<MallToken> token = repository.find(mallId);
    if (token.isEmpty()) {
      // 첫 설치: 권한 동의 화면으로
      return "redirect:" + urls.authorize(mallId, stateService.issue(mallId));
    }
    if (!token.get().isActive()) {
      return "redirect:/app/reconnect";
    }
    return "redirect:/app";
  }
}
