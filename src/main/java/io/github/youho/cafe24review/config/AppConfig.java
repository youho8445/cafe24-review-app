package io.github.youho.cafe24review.config;

import java.time.Clock;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
public class AppConfig {

  @Bean
  Clock clock() {
    return Clock.systemUTC();
  }

  /** 카페24 호출용 RestClient. 토큰 갱신은 DB 행 잠금 안에서 호출되므로 타임아웃을 짧게 둔다. */
  @Bean
  RestClient cafe24RestClient(RestClient.Builder builder) {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofSeconds(3));
    factory.setReadTimeout(Duration.ofSeconds(10));
    return builder.requestFactory(factory).build();
  }
}
