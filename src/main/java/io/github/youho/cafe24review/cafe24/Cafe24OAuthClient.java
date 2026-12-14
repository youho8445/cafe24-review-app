package io.github.youho.cafe24review.cafe24;

import io.github.youho.cafe24review.config.Cafe24Properties;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * 카페24 토큰 엔드포인트 호출.
 *
 * <p>Spring Security OAuth2 Client를 쓰지 않는다. 몰마다 authorize·token 호스트가 달라 정적 ClientRegistration과 맞지
 * 않고, 이 앱은 로그인이 아니라 서버가 몰 토큰을 보관하는 구조라서다.
 */
@Component
public class Cafe24OAuthClient {

  private final RestClient restClient;
  private final Cafe24Urls urls;
  private final Cafe24Properties props;

  public Cafe24OAuthClient(RestClient cafe24RestClient, Cafe24Urls urls, Cafe24Properties props) {
    this.restClient = cafe24RestClient;
    this.urls = urls;
    this.props = props;
  }

  /** authorization code(유효 1분, 1회용)를 토큰으로 교환한다. */
  public TokenResponse exchangeCode(String mallId, String code) {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "authorization_code");
    form.add("code", code);
    form.add("redirect_uri", props.redirectUri());
    return post(mallId, form);
  }

  /** 갱신하면 새 refresh token이 발급되고 기존 refresh token은 폐기된다(공식 인증 가이드). */
  public TokenResponse refresh(String mallId, String refreshToken) {
    MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
    form.add("grant_type", "refresh_token");
    form.add("refresh_token", refreshToken);
    return post(mallId, form);
  }

  private TokenResponse post(String mallId, MultiValueMap<String, String> form) {
    try {
      TokenResponse body =
          restClient
              .post()
              .uri(urls.token(mallId))
              .header(HttpHeaders.AUTHORIZATION, basicAuth())
              .contentType(MediaType.APPLICATION_FORM_URLENCODED)
              .body(form)
              .retrieve()
              .body(TokenResponse.class);
      if (body == null || body.accessToken() == null || body.refreshToken() == null) {
        throw new Cafe24OAuthException("empty token response", null);
      }
      return body;
    } catch (HttpClientErrorException e) {
      if (e.getResponseBodyAsString().contains("invalid_grant")) {
        throw new InvalidGrantException("invalid_grant from token endpoint");
      }
      throw new Cafe24OAuthException("token request rejected: " + e.getStatusCode(), e);
    } catch (RestClientException e) {
      throw new Cafe24OAuthException("token request failed", e);
    }
  }

  private String basicAuth() {
    String raw = props.clientId() + ":" + props.clientSecret();
    return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
  }
}
