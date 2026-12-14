package io.github.youho.cafe24review.cafe24;

import io.github.youho.cafe24review.config.Cafe24Properties;
import java.net.URI;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

/** 카페24 OAuth·API 주소. 공식 문서: OAuth 2.0 인증 가이드(scope는 공백으로 구분). */
@Component
public class Cafe24Urls {

  private final Cafe24Properties props;

  public Cafe24Urls(Cafe24Properties props) {
    this.props = props;
  }

  public String baseUrl(String mallId) {
    return props.apiBaseUrlTemplate().formatted(MallIds.require(mallId));
  }

  public URI authorize(String mallId, String state) {
    return UriComponentsBuilder.fromUriString(baseUrl(mallId) + "/api/v2/oauth/authorize")
        .queryParam("response_type", "code")
        .queryParam("client_id", props.clientId())
        .queryParam("state", state)
        .queryParam("redirect_uri", props.redirectUri())
        .queryParam("scope", String.join(" ", props.scopes()))
        .encode()
        .build()
        .toUri();
  }

  public URI token(String mallId) {
    return URI.create(baseUrl(mallId) + "/api/v2/oauth/token");
  }

  public URI admin(String mallId, String path) {
    return URI.create(baseUrl(mallId) + "/api/v2/admin" + path);
  }
}
