package io.github.youho.cafe24review.support;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;

import com.github.tomakehurst.wiremock.client.MappingBuilder;
import java.time.LocalDateTime;

/** 카페24 토큰 엔드포인트 응답(공식 인증 가이드의 응답 예시 형식). */
public final class Cafe24Stubs {

  public static final String TOKEN_PATH = "/api/v2/oauth/token";

  private Cafe24Stubs() {}

  public static String tokenJson(String access, String refresh) {
    LocalDateTime issued = LocalDateTime.parse("2026-12-14T15:00:00.000");
    return """
    {"access_token":"%s","expires_at":"%s","refresh_token":"%s",
     "refresh_token_expires_at":"%s","client_id":"test-client","mall_id":"myshop",
     "user_id":"myshop","scopes":["mall.read_store","mall.read_order"],
     "issued_at":"%s","shop_no":"1","token_type":"Bearer"}
    """
        .formatted(access, issued.plusHours(2), refresh, issued.plusDays(14), issued);
  }

  public static MappingBuilder refreshWith(String oldRefresh) {
    return post(urlEqualTo(TOKEN_PATH))
        .withRequestBody(containing("grant_type=refresh_token"))
        .withRequestBody(containing("refresh_token=" + oldRefresh));
  }

  public static MappingBuilder exchangeCode(String code) {
    return post(urlEqualTo(TOKEN_PATH))
        .withRequestBody(containing("grant_type=authorization_code"))
        .withRequestBody(containing("code=" + code));
  }

  public static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder tokenOk(
      String access, String refresh) {
    return aResponse()
        .withStatus(200)
        .withHeader("Content-Type", "application/json")
        .withBody(tokenJson(access, refresh));
  }

  public static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder invalidGrant() {
    return aResponse()
        .withStatus(400)
        .withHeader("Content-Type", "application/json")
        .withBody(
            "{\"error\":\"invalid_grant\",\"error_description\":\"Validation error: refresh_token\"}");
  }
}
