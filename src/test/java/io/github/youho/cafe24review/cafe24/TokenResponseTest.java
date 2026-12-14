package io.github.youho.cafe24review.cafe24;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class TokenResponseTest {

  @Test
  void 시간대_없는_만료시각을_유효기간으로_바꾼다() {
    LocalDateTime issued = LocalDateTime.parse("2021-03-01T12:00:00.000");
    var response =
        new TokenResponse(
            "at",
            LocalDateTime.parse("2021-03-01T14:00:00.000"),
            "rt",
            LocalDateTime.parse("2021-03-15T12:00:00.000"),
            "yourmall",
            List.of(),
            issued);
    assertThat(response.accessTokenLifetime()).isEqualTo(Duration.ofHours(2));
    assertThat(response.refreshTokenLifetime()).isEqualTo(Duration.ofDays(14));
  }
}
