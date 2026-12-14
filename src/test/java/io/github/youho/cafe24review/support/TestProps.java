package io.github.youho.cafe24review.support;

import io.github.youho.cafe24review.config.Cafe24Properties;
import io.github.youho.cafe24review.config.Cafe24Properties.HmacMode;
import io.github.youho.cafe24review.config.TokenProperties;
import java.time.Duration;
import java.util.List;

public final class TestProps {

  public static final String CLIENT_SECRET = "test-secret";
  public static final String ENCRYPTION_KEY =
      "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY="; // 32 bytes

  private TestProps() {}

  public static Cafe24Properties cafe24(HmacMode mode) {
    return new Cafe24Properties(
        "test-client",
        CLIENT_SECRET,
        "https://app.example/cafe24/oauth/callback",
        List.of("mall.read_store", "mall.read_order"),
        "https://%s.cafe24api.com",
        new Cafe24Properties.Launch(mode, Duration.ofHours(2), false),
        Duration.ofMinutes(10));
  }

  public static TokenProperties token() {
    return new TokenProperties(
        ENCRYPTION_KEY, Duration.ofMinutes(10), Duration.ofDays(3), 5, Duration.ofHours(2));
  }
}
