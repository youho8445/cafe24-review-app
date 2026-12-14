package io.github.youho.cafe24review.it;

import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static io.github.youho.cafe24review.support.Cafe24Stubs.exchangeCode;
import static io.github.youho.cafe24review.support.Cafe24Stubs.tokenOk;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.youho.cafe24review.support.AbstractIntegrationTest;
import io.github.youho.cafe24review.support.Cafe24Stubs;
import io.github.youho.cafe24review.support.LaunchQueries;
import io.github.youho.cafe24review.support.TestProps;
import io.github.youho.cafe24review.token.MallTokenRepository;
import io.github.youho.cafe24review.token.MallTokenStatus;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@DisplayName("설치: 앱 실행 → 권한 동의 → 콜백 → 토큰 저장")
class InstallFlowIT extends AbstractIntegrationTest {

  @Autowired MallTokenRepository repository;

  @Test
  @DisplayName("처음 실행하면 state를 붙여 동의 화면으로 보내고, 콜백에서 토큰을 암호화해 저장한다")
  void firstInstall() throws Exception {
    var launch =
        get("/cafe24/launch?" + LaunchQueries.signed("myshop", T0, TestProps.CLIENT_SECRET));
    assertThat(launch.statusCode()).isEqualTo(302);
    URI authorize = URI.create(location(launch));
    assertThat(authorize.getPath()).isEqualTo("/api/v2/oauth/authorize");
    assertThat(authorize.getRawQuery()).contains("scope=mall.read_store%20mall.read_order");
    Map<String, String> q = query(authorize);
    assertThat(q).containsEntry("response_type", "code").containsEntry("client_id", "test-client");

    CAFE24.stubFor(exchangeCode("code-1").willReturn(tokenOk("at-1", "rt-1")));
    var callback = get("/cafe24/oauth/callback?code=code-1&state=" + q.get("state"));
    assertThat(callback.statusCode()).isEqualTo(302);
    assertThat(location(callback)).endsWith("/app");

    var token = repository.find("myshop").orElseThrow();
    assertThat(token.status()).isEqualTo(MallTokenStatus.ACTIVE);
    assertThat(token.accessTokenEnc()).doesNotContain("at-1");
    assertThat(token.refreshTokenEnc()).doesNotContain("rt-1");
    assertThat(token.accessExpiresAt()).isEqualTo(T0.plusSeconds(2 * 3600));
    assertThat(token.refreshExpiresAt()).isEqualTo(T0.plusSeconds(14 * 24 * 3600));

    var dashboard = get("/app");
    assertThat(dashboard.statusCode()).isEqualTo(200);
    assertThat(dashboard.body()).contains("myshop");
  }

  @Test
  @DisplayName("state는 한 번만 쓸 수 있다")
  void stateIsSingleUse() throws Exception {
    var launch =
        get("/cafe24/launch?" + LaunchQueries.signed("myshop", T0, TestProps.CLIENT_SECRET));
    String state = query(URI.create(location(launch))).get("state");
    CAFE24.stubFor(exchangeCode("code-1").willReturn(tokenOk("at-1", "rt-1")));

    assertThat(get("/cafe24/oauth/callback?code=code-1&state=" + state).statusCode())
        .isEqualTo(302);
    assertThat(get("/cafe24/oauth/callback?code=code-1&state=" + state).statusCode())
        .isEqualTo(400);
    CAFE24.verify(1, postRequestedFor(urlEqualTo(Cafe24Stubs.TOKEN_PATH)));
  }

  @Test
  @DisplayName("만료된 state는 거절한다")
  void expiredState() throws Exception {
    var launch =
        get("/cafe24/launch?" + LaunchQueries.signed("myshop", T0, TestProps.CLIENT_SECRET));
    String state = query(URI.create(location(launch))).get("state");
    clock.advance(java.time.Duration.ofMinutes(11));
    assertThat(get("/cafe24/oauth/callback?code=code-1&state=" + state).statusCode())
        .isEqualTo(400);
  }

  @Test
  @DisplayName("서명이 틀린 실행 요청은 403이고 세션도 만들지 않는다")
  void badHmac() throws Exception {
    var launch = get("/cafe24/launch?" + LaunchQueries.signed("myshop", T0, "wrong-secret"));
    assertThat(launch.statusCode()).isEqualTo(403);
    assertThat(get("/app").statusCode()).isEqualTo(401);
  }

  @Test
  @DisplayName("세션 없이 /app에 오면 401")
  void noSession() throws Exception {
    assertThat(get("/app").statusCode()).isEqualTo(401);
  }

  private static Map<String, String> query(URI uri) {
    return Arrays.stream(uri.getRawQuery().split("&"))
        .map(p -> p.split("=", 2))
        .collect(
            Collectors.toMap(
                p -> p[0],
                p -> URLDecoder.decode(p.length > 1 ? p[1] : "", StandardCharsets.UTF_8)));
  }
}
