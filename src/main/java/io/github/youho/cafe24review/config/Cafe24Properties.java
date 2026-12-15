package io.github.youho.cafe24review.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 카페24 앱 설정.
 *
 * @param clientId 개발자센터에서 발급한 Client ID
 * @param clientSecret 개발자센터에서 발급한 Client Secret (환경변수로만 주입)
 * @param redirectUri 개발자센터에 등록한 Redirect URI (HTTPS)
 * @param scopes 요청할 권한 목록
 * @param apiBaseUrlTemplate 몰별 API 주소 템플릿. %s 자리에 mall_id가 들어간다. 테스트에서는 WireMock 주소로 바꾼다.
 * @param launch 앱 실행(App URL) 검증 설정
 * @param stateTtl OAuth state 유효 시간
 */
@ConfigurationProperties("cafe24")
public record Cafe24Properties(
    String clientId,
    String clientSecret,
    String redirectUri,
    List<String> scopes,
    String apiBaseUrlTemplate,
    Launch launch,
    Duration stateTtl) {

  /**
   * @param hmacMode ENFORCE(기본): 서명이 맞지 않으면 403. REPORT_ONLY: 불일치를 로그로만 남기고 통과. 서명 방식이 바뀐 것 같을 때
   *     테스트몰에서 진단용으로만 쓴다.
   * @param timestampTolerance 실행 timestamp 허용 오차
   * @param allowInsecure prod 프로필에서 REPORT_ONLY로 기동하려면 true여야 한다(환경변수 ALLOW_INSECURE_LAUNCH). 진단용
   *     테스트 배포에서만 잠깐 켠다.
   */
  public record Launch(HmacMode hmacMode, Duration timestampTolerance, boolean allowInsecure) {}

  public enum HmacMode {
    ENFORCE,
    REPORT_ONLY
  }
}
