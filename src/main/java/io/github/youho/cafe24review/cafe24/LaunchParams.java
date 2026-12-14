package io.github.youho.cafe24review.cafe24;

/** 앱 실행(App URL) 쿼리에서 검증을 통과한 값. */
public record LaunchParams(String mallId, String userId, String shopNo) {}
