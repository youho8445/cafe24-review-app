package io.github.youho.cafe24review.support;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;

import com.github.tomakehurst.wiremock.WireMockServer;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.tidb.TiDBContainer;

/**
 * 통합 테스트 공통. 운영과 같은 TiDB를 Testcontainers로 띄우고, 카페24는 WireMock으로 흉내 낸다.
 *
 * <p>컨테이너와 WireMock은 JVM당 한 번만 띄운다(싱글턴). 테스트 클래스마다 띄우면 Spring 컨텍스트 캐시가 죽은 컨테이너를 가리키게 된다.
 */
@Tag("integration")
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "app.scheduling.enabled=false")
@Import(AbstractIntegrationTest.TestClockConfig.class)
public abstract class AbstractIntegrationTest {

  public static final Instant T0 = Instant.parse("2026-12-14T06:00:00Z");

  protected static final TiDBContainer TIDB = new TiDBContainer("pingcap/tidb:v8.5.4");
  protected static final WireMockServer CAFE24 = new WireMockServer(options().dynamicPort());

  static {
    TIDB.start();
    CAFE24.start();
  }

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    registry.add("spring.datasource.url", TIDB::getJdbcUrl);
    registry.add("spring.datasource.username", TIDB::getUsername);
    registry.add("spring.datasource.password", TIDB::getPassword);
    // 모든 몰을 WireMock 하나로 보낸다(템플릿에 %s가 없으면 mall_id는 무시된다).
    registry.add("cafe24.api-base-url-template", CAFE24::baseUrl);
    registry.add("cafe24.client-id", () -> "test-client");
    registry.add("cafe24.client-secret", () -> TestProps.CLIENT_SECRET);
    registry.add("cafe24.redirect-uri", () -> "https://app.example/cafe24/oauth/callback");
    registry.add("app.token.encryption-key", () -> TestProps.ENCRYPTION_KEY);
  }

  @TestConfiguration
  static class TestClockConfig {
    @Bean
    @Primary
    MutableClock testClock() {
      return new MutableClock(T0);
    }
  }

  @Autowired protected MutableClock clock;
  @Autowired protected JdbcClient jdbc;
  @LocalServerPort protected int port;

  protected HttpClient browser;

  @BeforeEach
  void resetState() {
    CAFE24.resetAll();
    jdbc.sql("DELETE FROM mall_token").update();
    jdbc.sql("DELETE FROM oauth_state").update();
    clock.set(T0);
    browser =
        HttpClient.newBuilder()
            .cookieHandler(new CookieManager())
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
  }

  protected HttpResponse<String> get(String pathAndQuery) throws Exception {
    return browser.send(
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + pathAndQuery)).GET().build(),
        HttpResponse.BodyHandlers.ofString());
  }

  protected HttpResponse<String> post(String path) throws Exception {
    return browser.send(
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .POST(HttpRequest.BodyPublishers.noBody())
            .build(),
        HttpResponse.BodyHandlers.ofString());
  }

  protected static String location(HttpResponse<?> response) {
    return response.headers().firstValue("Location").orElse("");
  }
}
