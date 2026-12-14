package io.github.youho.cafe24review.cafe24;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MallIdsTest {

  @ParameterizedTest
  @ValueSource(strings = {"myshop", "shop-01", "a1"})
  void 허용(String mallId) {
    assertThat(MallIds.require(mallId)).isEqualTo(mallId);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "A", "evil.com/x?", "my_shop", "-shop", "shop.cafe24api.com#"})
  void 호스트_주입_차단(String mallId) {
    assertThatThrownBy(() -> MallIds.require(mallId)).isInstanceOf(IllegalArgumentException.class);
  }
}
