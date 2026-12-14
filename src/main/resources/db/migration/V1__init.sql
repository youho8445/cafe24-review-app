-- TiDB / MySQL 호환. 시각은 모두 UTC.

CREATE TABLE mall_token (
    mall_id                    VARCHAR(50)   NOT NULL,
    access_token_enc           VARCHAR(1024) NOT NULL COMMENT 'AES-GCM, Base64',
    refresh_token_enc          VARCHAR(1024) NOT NULL COMMENT 'AES-GCM, Base64',
    access_expires_at          DATETIME(3)   NOT NULL,
    refresh_expires_at         DATETIME(3)   NOT NULL,
    scopes                     VARCHAR(1000) NOT NULL,
    status                     VARCHAR(20)   NOT NULL COMMENT 'ACTIVE | REAUTH_REQUIRED',
    status_reason              VARCHAR(200)  NULL,
    refresh_window_started_at  DATETIME(3)   NULL,
    refresh_count_in_window    INT           NOT NULL DEFAULT 0,
    installed_at               DATETIME(3)   NOT NULL,
    updated_at                 DATETIME(3)   NOT NULL,
    version                    BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (mall_id),
    KEY idx_mall_token_status_refresh (status, refresh_expires_at)
);

CREATE TABLE oauth_state (
    state        VARCHAR(64) NOT NULL,
    mall_id      VARCHAR(50) NOT NULL,
    created_at   DATETIME(3) NOT NULL,
    expires_at   DATETIME(3) NOT NULL,
    consumed_at  DATETIME(3) NULL,
    PRIMARY KEY (state),
    KEY idx_oauth_state_expires (expires_at)
);
