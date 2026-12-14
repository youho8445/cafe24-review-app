package io.github.youho.cafe24review.cafe24;

/** 그 밖의 토큰 요청 실패(네트워크, 5xx 등). 나중에 다시 시도할 수 있다. */
public class Cafe24OAuthException extends RuntimeException {
  public Cafe24OAuthException(String message, Throwable cause) {
    super(message, cause);
  }
}
