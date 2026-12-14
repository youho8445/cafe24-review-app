package io.github.youho.cafe24review.install;

import io.github.youho.cafe24review.cafe24.Cafe24OAuthClient;
import io.github.youho.cafe24review.cafe24.TokenResponse;
import io.github.youho.cafe24review.token.MallTokenRepository;
import io.github.youho.cafe24review.token.TokenCipher;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 설치·재연결: authorization code를 토큰으로 바꿔 암호화 저장한다. */
@Service
public class InstallService {

  private static final Logger log = LoggerFactory.getLogger(InstallService.class);

  private final Cafe24OAuthClient oauthClient;
  private final MallTokenRepository repository;
  private final TokenCipher cipher;
  private final Clock clock;

  public InstallService(
      Cafe24OAuthClient oauthClient,
      MallTokenRepository repository,
      TokenCipher cipher,
      Clock clock) {
    this.oauthClient = oauthClient;
    this.repository = repository;
    this.cipher = cipher;
    this.clock = clock;
  }

  public void complete(String mallId, String code) {
    TokenResponse response = oauthClient.exchangeCode(mallId, code);
    Instant now = clock.instant();
    repository.upsertInstalled(
        mallId,
        cipher.encrypt(response.accessToken(), mallId, "access_token"),
        cipher.encrypt(response.refreshToken(), mallId, "refresh_token"),
        now.plus(response.accessTokenLifetime()),
        now.plus(response.refreshTokenLifetime()),
        response.scopes() == null ? "" : String.join(" ", response.scopes()),
        now);
    log.info("mall connected mall_id={}", mallId);
  }
}
