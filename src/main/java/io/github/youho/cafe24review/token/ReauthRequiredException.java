package io.github.youho.cafe24review.token;

/** 이 몰은 재연결 전까지 카페24 API를 부를 수 없다. 셀러 화면은 재연결 안내로 보낸다. */
public class ReauthRequiredException extends RuntimeException {
  private final String mallId;

  public ReauthRequiredException(String mallId) {
    super("reauthorization required for mall " + mallId);
    this.mallId = mallId;
  }

  public String mallId() {
    return mallId;
  }
}
