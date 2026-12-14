package io.github.youho.cafe24review.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.youho.cafe24review.config.TokenProperties;
import io.github.youho.cafe24review.support.TestProps;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class TokenCipherTest {

  private final TokenCipher cipher = new TokenCipher(TestProps.token());

  @Test
  void 암호화_후_복호화하면_원문이_나온다() {
    String enc = cipher.encrypt("secret-token", "myshop", "access_token");
    assertThat(enc).doesNotContain("secret-token");
    assertThat(cipher.decrypt(enc, "myshop", "access_token")).isEqualTo("secret-token");
  }

  @Test
  void 같은_값도_매번_다른_암호문이_나온다() {
    assertThat(cipher.encrypt("t", "myshop", "access_token"))
        .isNotEqualTo(cipher.encrypt("t", "myshop", "access_token"));
  }

  @Test
  void 다른_몰이나_다른_칼럼으로_옮긴_암호문은_복호화되지_않는다() {
    String enc = cipher.encrypt("secret-token", "myshop", "access_token");
    assertThatThrownBy(() -> cipher.decrypt(enc, "othershop", "access_token"))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> cipher.decrypt(enc, "myshop", "refresh_token"))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void 키_길이가_32바이트가_아니면_기동하지_않는다() {
    var props = new TokenProperties("c2hvcnQ=", Duration.ZERO, Duration.ZERO, 5, Duration.ZERO);
    assertThatThrownBy(() -> new TokenCipher(props)).isInstanceOf(IllegalStateException.class);
  }
}
