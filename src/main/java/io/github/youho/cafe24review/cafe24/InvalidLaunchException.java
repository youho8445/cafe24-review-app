package io.github.youho.cafe24review.cafe24;

/** 앱 실행 요청의 서명이나 시각이 맞지 않음. 403으로 응답한다. */
public class InvalidLaunchException extends RuntimeException {
  public InvalidLaunchException(String message) {
    super(message);
  }
}
