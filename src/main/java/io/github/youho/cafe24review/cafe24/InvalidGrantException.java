package io.github.youho.cafe24review.cafe24;

/** refresh token 또는 authorization code가 만료·폐기됨. 재시도해도 소용없고 재인증이 필요하다. */
public class InvalidGrantException extends RuntimeException {
  public InvalidGrantException(String message) {
    super(message);
  }
}
