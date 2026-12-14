package io.github.youho.cafe24review.token;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** mall_token 접근. 시각은 모두 UTC LocalDateTime으로 저장한다(DB·커넥션 시간대에 영향받지 않게). */
@Repository
public class MallTokenRepository {

  private static final String COLUMNS =
      """
      mall_id, access_token_enc, refresh_token_enc, access_expires_at, refresh_expires_at,
      scopes, status, status_reason, refresh_window_started_at, refresh_count_in_window, updated_at
      """;

  private final JdbcClient jdbc;

  public MallTokenRepository(JdbcClient jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<MallToken> find(String mallId) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM mall_token WHERE mall_id = ?")
        .param(mallId)
        .query(MallTokenRepository::map)
        .optional();
  }

  /** 트랜잭션 안에서만 호출한다. 기본키로 한 행만 잠근다(TiDB 비관적 트랜잭션). */
  public Optional<MallToken> findForUpdate(String mallId) {
    return jdbc.sql("SELECT " + COLUMNS + " FROM mall_token WHERE mall_id = ? FOR UPDATE")
        .param(mallId)
        .query(MallTokenRepository::map)
        .optional();
  }

  /** 설치·재연결. 상태를 ACTIVE로 되돌리고 갱신 횟수 창을 초기화한다. */
  public void upsertInstalled(
      String mallId,
      String accessTokenEnc,
      String refreshTokenEnc,
      Instant accessExpiresAt,
      Instant refreshExpiresAt,
      String scopes,
      Instant now) {
    jdbc.sql(
            """
            INSERT INTO mall_token (mall_id, access_token_enc, refresh_token_enc, access_expires_at,
                refresh_expires_at, scopes, status, status_reason, refresh_window_started_at,
                refresh_count_in_window, installed_at, updated_at)
            VALUES (:mallId, :access, :refresh, :accessExp, :refreshExp, :scopes, 'ACTIVE', NULL,
                NULL, 0, :now, :now)
            ON DUPLICATE KEY UPDATE access_token_enc = VALUES(access_token_enc),
                refresh_token_enc = VALUES(refresh_token_enc),
                access_expires_at = VALUES(access_expires_at),
                refresh_expires_at = VALUES(refresh_expires_at),
                scopes = VALUES(scopes), status = 'ACTIVE', status_reason = NULL,
                refresh_window_started_at = NULL, refresh_count_in_window = 0,
                updated_at = VALUES(updated_at), version = version + 1
            """)
        .param("mallId", mallId)
        .param("access", accessTokenEnc)
        .param("refresh", refreshTokenEnc)
        .param("accessExp", utc(accessExpiresAt))
        .param("refreshExp", utc(refreshExpiresAt))
        .param("scopes", scopes)
        .param("now", utc(now))
        .update();
  }

  public void updateRefreshed(
      String mallId,
      String accessTokenEnc,
      String refreshTokenEnc,
      Instant accessExpiresAt,
      Instant refreshExpiresAt,
      Instant windowStartedAt,
      int countInWindow,
      Instant now) {
    jdbc.sql(
            """
            UPDATE mall_token SET access_token_enc = :access, refresh_token_enc = :refresh,
                access_expires_at = :accessExp, refresh_expires_at = :refreshExp,
                refresh_window_started_at = :windowStart, refresh_count_in_window = :count,
                updated_at = :now, version = version + 1
            WHERE mall_id = :mallId
            """)
        .param("mallId", mallId)
        .param("access", accessTokenEnc)
        .param("refresh", refreshTokenEnc)
        .param("accessExp", utc(accessExpiresAt))
        .param("refreshExp", utc(refreshExpiresAt))
        .param("windowStart", utc(windowStartedAt))
        .param("count", countInWindow)
        .param("now", utc(now))
        .update();
  }

  public void markReauthRequired(String mallId, String reason, Instant now) {
    jdbc.sql(
            """
            UPDATE mall_token SET status = 'REAUTH_REQUIRED', status_reason = :reason,
                updated_at = :now, version = version + 1
            WHERE mall_id = :mallId
            """)
        .param("mallId", mallId)
        .param("reason", reason)
        .param("now", utc(now))
        .update();
  }

  /** keep-alive 대상: ACTIVE이고 refresh token 만료가 threshold 안으로 다가온 몰. */
  public List<String> findMallIdsWithRefreshExpiringBefore(Instant threshold) {
    return jdbc.sql(
            "SELECT mall_id FROM mall_token WHERE status = 'ACTIVE' AND refresh_expires_at < ?")
        .param(utc(threshold))
        .query(String.class)
        .list();
  }

  private static MallToken map(ResultSet rs, int rowNum) throws SQLException {
    return new MallToken(
        rs.getString("mall_id"),
        rs.getString("access_token_enc"),
        rs.getString("refresh_token_enc"),
        instant(rs, "access_expires_at"),
        instant(rs, "refresh_expires_at"),
        rs.getString("scopes"),
        MallTokenStatus.valueOf(rs.getString("status")),
        rs.getString("status_reason"),
        instant(rs, "refresh_window_started_at"),
        rs.getInt("refresh_count_in_window"),
        instant(rs, "updated_at"));
  }

  private static Instant instant(ResultSet rs, String column) throws SQLException {
    LocalDateTime value = rs.getObject(column, LocalDateTime.class);
    return value == null ? null : value.toInstant(ZoneOffset.UTC);
  }

  private static LocalDateTime utc(Instant instant) {
    return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
  }
}
