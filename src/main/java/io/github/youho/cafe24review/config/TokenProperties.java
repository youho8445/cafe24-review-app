package io.github.youho.cafe24review.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 토큰 보관·갱신 설정.
 *
 * @param encryptionKey AES-256 키(Base64, 32바이트). 환경변수 TOKEN_ENCRYPTION_KEY로만 주입한다.
 * @param refreshSkew access token 만료 이 시간 전부터 갱신한다.
 * @param keepAliveThreshold refresh token 만료가 이 시간 안으로 다가오면 keep-alive 갱신을 한다.
 * @param maxRefreshesPerWindow 쇼핑몰당 갱신 상한(앱 자체 상한)
 * @param refreshWindow 갱신 상한을 세는 시간 창
 */
@ConfigurationProperties("app.token")
public record TokenProperties(
    String encryptionKey,
    Duration refreshSkew,
    Duration keepAliveThreshold,
    int maxRefreshesPerWindow,
    Duration refreshWindow) {}
