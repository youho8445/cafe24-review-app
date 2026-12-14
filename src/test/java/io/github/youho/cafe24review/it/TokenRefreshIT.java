package io.github.youho.cafe24review.it;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static io.github.youho.cafe24review.support.Cafe24Stubs.exchangeCode;
import static io.github.youho.cafe24review.support.Cafe24Stubs.invalidGrant;
import static io.github.youho.cafe24review.support.Cafe24Stubs.refreshWith;
import static io.github.youho.cafe24review.support.Cafe24Stubs.tokenOk;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.client.WireMock;
import io.github.youho.cafe24review.cafe24.Cafe24AdminApi;
import io.github.youho.cafe24review.install.InstallService;
import io.github.youho.cafe24review.support.AbstractIntegrationTest;
import io.github.youho.cafe24review.support.Cafe24Stubs;
import io.github.youho.cafe24review.support.LaunchQueries;
import io.github.youho.cafe24review.support.TestProps;
import io.github.youho.cafe24review.token.AccessTokenProvider;
import io.github.youho.cafe24review.token.MallTokenRepository;
import io.github.youho.cafe24review.token.MallTokenStatus;
import io.github.youho.cafe24review.token.ReauthRequiredException;
import io.github.youho.cafe24review.token.RefreshOutcome;
import io.github.youho.cafe24review.token.TokenKeepAliveJob;
import io.github.youho.cafe24review.token.TokenRefresher;
import io.github.youho.cafe24review.token.TokenUnavailableException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@DisplayName("토큰 갱신: 2시간 만료·회전·동시성·재인증")
class TokenRefreshIT extends AbstractIntegrationTest {

  private static final String MALL = "myshop";
  private static final String PRODUCTS = "/api/v2/admin/products";

  @Autowired InstallService installService;
  @Autowired AccessTokenProvider tokens;
  @Autowired TokenRefresher refresher;
  @Autowired TokenKeepAliveJob keepAliveJob;
  @Autowired Cafe24AdminApi adminApi;
  @Autowired MallTokenRepository repository;

  @BeforeEach
  void install() {
    CAFE24.stubFor(exchangeCode("code-1").willReturn(tokenOk("at-1", "rt-1")));
    installService.complete(MALL, "code-1");
    CAFE24.resetRequests();
  }

  @Test
  @DisplayName("만료 10분 전까지는 저장된 토큰을 그대로 쓴다")
  void freshTokenIsReused() {
    clock.advance(Duration.ofMinutes(100));
    assertThat(tokens.accessToken(MALL)).isEqualTo("at-1");
    CAFE24.verify(0, postRequestedFor(urlEqualTo(Cafe24Stubs.TOKEN_PATH)));
  }

  @Test
  @DisplayName("1시간 55분이 지나면 호출 시점에 갱신하고, 다음 갱신엔 회전된 refresh token을 쓴다")
  void proactiveRefreshWithRotation() {
    CAFE24.stubFor(refreshWith("rt-1").willReturn(tokenOk("at-2", "rt-2")));
    CAFE24.stubFor(refreshWith("rt-2").willReturn(tokenOk("at-3", "rt-3")));

    clock.advance(Duration.ofMinutes(115));
    assertThat(tokens.accessToken(MALL)).isEqualTo("at-2");

    clock.advance(Duration.ofMinutes(115));
    assertThat(tokens.accessToken(MALL)).isEqualTo("at-3");
    CAFE24.verify(2, postRequestedFor(urlEqualTo(Cafe24Stubs.TOKEN_PATH)));
  }

  @Test
  @DisplayName("두 요청이 동시에 만료를 만나도 갱신은 한 번만 한다")
  void concurrentRefreshHappensOnce() throws Exception {
    CAFE24.stubFor(refreshWith("rt-1").willReturn(tokenOk("at-2", "rt-2").withFixedDelay(500)));
    clock.advance(Duration.ofMinutes(115));

    var pool = Executors.newFixedThreadPool(2);
    var start = new CountDownLatch(1);
    Callable<String> task =
        () -> {
          start.await();
          return tokens.accessToken(MALL);
        };
    var futures = List.of(pool.submit(task), pool.submit(task));
    start.countDown();
    for (var f : futures) {
      assertThat(f.get()).isEqualTo("at-2");
    }
    pool.shutdown();
    CAFE24.verify(1, postRequestedFor(urlEqualTo(Cafe24Stubs.TOKEN_PATH)));
  }

  @Test
  @DisplayName("API가 401을 주면 한 번 갱신하고 다시 호출한다")
  void unauthorizedTriggersOneRefreshAndRetry() {
    CAFE24.stubFor(
        WireMock.get(urlEqualTo(PRODUCTS))
            .withHeader("Authorization", equalTo("Bearer at-1"))
            .willReturn(aResponse().withStatus(401)));
    CAFE24.stubFor(
        WireMock.get(urlEqualTo(PRODUCTS))
            .withHeader("Authorization", equalTo("Bearer at-2"))
            .willReturn(
                aResponse()
                    .withHeader("Content-Type", "application/json")
                    .withBody("{\"products\":[]}")));
    CAFE24.stubFor(refreshWith("rt-1").willReturn(tokenOk("at-2", "rt-2")));

    String body = adminApi.get(MALL, "/products", String.class);

    assertThat(body).contains("products");
    CAFE24.verify(1, postRequestedFor(urlEqualTo(Cafe24Stubs.TOKEN_PATH)));
    CAFE24.verify(2, getRequestedFor(urlEqualTo(PRODUCTS)));
  }

  @Test
  @DisplayName("갱신 후에도 401이면 재인증 필요로 표시한다")
  void unauthorizedAfterRefreshMarksReauth() {
    CAFE24.stubFor(WireMock.get(urlEqualTo(PRODUCTS)).willReturn(aResponse().withStatus(401)));
    CAFE24.stubFor(refreshWith("rt-1").willReturn(tokenOk("at-2", "rt-2")));

    assertThatThrownBy(() -> adminApi.get(MALL, "/products", String.class))
        .isInstanceOf(ReauthRequiredException.class);
    assertThat(repository.find(MALL).orElseThrow().status())
        .isEqualTo(MallTokenStatus.REAUTH_REQUIRED);
  }

  @Test
  @DisplayName("갱신 상한(2시간 5회)에 걸리면 카페24를 부르지 않고 미룬다. 재인증으로 표시하지 않는다")
  void appCapDefers() {
    for (int i = 1; i <= 5; i++) {
      CAFE24.stubFor(refreshWith("rt-" + i).willReturn(tokenOk("at-" + (i + 1), "rt-" + (i + 1))));
      assertThat(refresher.refreshIfStillCurrent(MALL, "at-" + i))
          .isEqualTo(RefreshOutcome.REFRESHED);
    }
    CAFE24.resetRequests();

    assertThat(refresher.refreshIfStillCurrent(MALL, "at-6")).isEqualTo(RefreshOutcome.DEFERRED);
    CAFE24.verify(0, postRequestedFor(urlEqualTo(Cafe24Stubs.TOKEN_PATH)));

    CAFE24.stubFor(WireMock.get(urlEqualTo(PRODUCTS)).willReturn(aResponse().withStatus(401)));
    assertThatThrownBy(() -> adminApi.get(MALL, "/products", String.class))
        .isInstanceOf(TokenUnavailableException.class);
    assertThat(repository.find(MALL).orElseThrow().status()).isEqualTo(MallTokenStatus.ACTIVE);

    clock.advance(Duration.ofHours(2));
    CAFE24.stubFor(refreshWith("rt-6").willReturn(tokenOk("at-7", "rt-7")));
    assertThat(refresher.refreshIfStillCurrent(MALL, "at-6")).isEqualTo(RefreshOutcome.REFRESHED);
  }

  @Test
  @DisplayName("2주 동안 안 쓴 몰도 매일 점검 작업이 만료 3일 전에 갱신한다")
  void keepAliveRefreshesIdleMall() {
    CAFE24.stubFor(refreshWith("rt-1").willReturn(tokenOk("at-2", "rt-2")));

    clock.advance(Duration.ofDays(10));
    keepAliveJob.run();
    CAFE24.verify(0, postRequestedFor(urlEqualTo(Cafe24Stubs.TOKEN_PATH)));

    clock.advance(Duration.ofDays(1).plusHours(1));
    keepAliveJob.run();
    CAFE24.verify(1, postRequestedFor(urlEqualTo(Cafe24Stubs.TOKEN_PATH)));
    assertThat(repository.find(MALL).orElseThrow().refreshExpiresAt())
        .isEqualTo(clock.instant().plus(Duration.ofDays(14)));
  }

  @Test
  @DisplayName("refresh token이 거절되면 재인증 필요 → 셀러 화면 재연결 → 다시 ACTIVE")
  void invalidGrantLeadsToReconnect() throws Exception {
    CAFE24.stubFor(refreshWith("rt-1").willReturn(invalidGrant()));
    clock.advance(Duration.ofMinutes(115));

    assertThatThrownBy(() -> tokens.accessToken(MALL)).isInstanceOf(ReauthRequiredException.class);
    assertThat(repository.find(MALL).orElseThrow().status())
        .isEqualTo(MallTokenStatus.REAUTH_REQUIRED);

    var launch =
        get(
            "/cafe24/launch?"
                + LaunchQueries.signed(MALL, clock.instant(), TestProps.CLIENT_SECRET));
    assertThat(location(launch)).endsWith("/app/reconnect");

    var page = get("/app/reconnect");
    assertThat(page.statusCode()).isEqualTo(200);
    assertThat(page.body()).contains("다시 연결");

    var reconnect = post("/app/reconnect");
    assertThat(reconnect.statusCode()).isEqualTo(302);
    String rawQuery = URI.create(location(reconnect)).getRawQuery();
    String state =
        java.util.Arrays.stream(rawQuery.split("&"))
            .filter(p -> p.startsWith("state="))
            .findFirst()
            .orElseThrow()
            .substring(6);

    CAFE24.stubFor(exchangeCode("code-2").willReturn(tokenOk("at-9", "rt-9")));
    var callback = get("/cafe24/oauth/callback?code=code-2&state=" + state);
    assertThat(location(callback)).endsWith("/app");
    assertThat(repository.find(MALL).orElseThrow().status()).isEqualTo(MallTokenStatus.ACTIVE);
    assertThat(tokens.accessToken(MALL)).isEqualTo("at-9");
    assertThat(get("/app").statusCode()).isEqualTo(200);
  }
}
