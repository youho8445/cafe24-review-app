package io.github.youho.cafe24review.token;

/** 토큰이 없거나(미설치) 갱신이 미뤄져 지금은 쓸 수 있는 access token이 없다. */
public class TokenUnavailableException extends RuntimeException {
  public TokenUnavailableException(String message) {
    super(message);
  }
}
