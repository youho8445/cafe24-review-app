package io.github.youho.cafe24review.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.youho.cafe24review.config.Cafe24Properties.HmacMode;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

@DisplayName("prod에서 서명 검증을 끈 채 기동하지 못하게 막는다")
class LaunchModeGuardTest {

  @Test
  void prod에서_REPORT_ONLY면_허용_플래그_없이는_기동을_거부한다() {
    assertThatThrownBy(() -> new LaunchModeGuard(props(HmacMode.REPORT_ONLY, false), env("prod")))
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("ALLOW_INSECURE_LAUNCH");
  }

  @Test
  void prod에서_REPORT_ONLY라도_허용_플래그가_있으면_경고만_남기고_기동한다() {
    assertThatCode(() -> new LaunchModeGuard(props(HmacMode.REPORT_ONLY, true), env("prod")))
        .doesNotThrowAnyException();
  }

  @Test
  void prod에서_ENFORCE면_기동한다() {
    assertThatCode(() -> new LaunchModeGuard(props(HmacMode.ENFORCE, false), env("prod")))
        .doesNotThrowAnyException();
  }

  @Test
  void prod가_아니면_REPORT_ONLY로_기동한다() {
    assertThatCode(() -> new LaunchModeGuard(props(HmacMode.REPORT_ONLY, false), env()))
        .doesNotThrowAnyException();
  }

  private static MockEnvironment env(String... profiles) {
    MockEnvironment env = new MockEnvironment();
    env.setActiveProfiles(profiles);
    return env;
  }

  private static Cafe24Properties props(HmacMode mode, boolean allowInsecure) {
    return new Cafe24Properties(
        "id",
        "secret",
        "https://app.example/cb",
        List.of("mall.read_store"),
        "https://%s.cafe24api.com",
        new Cafe24Properties.Launch(mode, Duration.ofHours(2), allowInsecure),
        Duration.ofMinutes(10));
  }
}
