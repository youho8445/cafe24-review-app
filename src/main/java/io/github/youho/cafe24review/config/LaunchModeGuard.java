package io.github.youho.cafe24review.config;

import io.github.youho.cafe24review.config.Cafe24Properties.HmacMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * 실행 서명 검증을 끈 채(REPORT_ONLY) 운영에 나가는 사고를 막는다.
 *
 * <p>REPORT_ONLY에서는 서명이 틀린 요청도 통과하므로, 누구나 mall_id만 바꿔 다른 쇼핑몰 화면을 열 수 있다. prod 프로필에서 REPORT_ONLY면
 * ALLOW_INSECURE_LAUNCH=true가 없는 한 기동을 거부하고, 허용된 경우에도 시작할 때 크게 경고한다.
 */
@Component
public class LaunchModeGuard {

  private static final Logger log = LoggerFactory.getLogger(LaunchModeGuard.class);

  static final String REFUSAL =
      "cafe24.launch.hmac-mode=REPORT_ONLY is not allowed with the prod profile."
          + " Set CAFE24_LAUNCH_HMAC_MODE=ENFORCE, or set ALLOW_INSECURE_LAUNCH=true"
          + " only for a temporary test-mall deployment.";

  public LaunchModeGuard(Cafe24Properties props, Environment environment) {
    if (props.launch().hmacMode() != HmacMode.REPORT_ONLY) {
      return;
    }
    boolean prod = environment.acceptsProfiles(Profiles.of("prod"));
    if (prod && !props.launch().allowInsecure()) {
      log.error(banner("STARTUP REFUSED: " + REFUSAL));
      throw new IllegalStateException(REFUSAL);
    }
    log.warn(
        banner(
            "LAUNCH HMAC VERIFICATION IS OFF (REPORT_ONLY)"
                + (prod ? " ON PROD via ALLOW_INSECURE_LAUNCH=true" : "")
                + ". Requests with a wrong signature are accepted."
                + " Switch to ENFORCE before the Cafe24 review request."));
  }

  private static String banner(String message) {
    String line = "!".repeat(78);
    return "\n" + line + "\n!!! " + message + "\n" + line;
  }
}
