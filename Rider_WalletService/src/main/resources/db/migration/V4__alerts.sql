-- Operational alerts (low agent float, large transfers, ledger mismatches, undelivered events). Each organization chooses
-- who is told by email (through the notification service) and the amounts that trigger an alert.

CREATE TABLE wallet_alert_settings (
    tenant_id              VARCHAR(64)   PRIMARY KEY,
    enabled                BOOLEAN       NOT NULL DEFAULT TRUE,
    recipients             VARCHAR(1000) NOT NULL DEFAULT '',
    low_float_threshold    NUMERIC(18,2) NULL,
    large_transfer_threshold NUMERIC(18,2) NULL,
    large_transfer_cursor  TIMESTAMPTZ   NULL,
    updated_by             VARCHAR(80)   NULL,
    updated_at             TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_alert_low_float CHECK (low_float_threshold IS NULL OR low_float_threshold > 0),
    CONSTRAINT ck_alert_large CHECK (large_transfer_threshold IS NULL OR large_transfer_threshold > 0)
);

CREATE TABLE wallet_alert (
    id               UUID          PRIMARY KEY,
    tenant_id        VARCHAR(64)   NOT NULL,
    alert_type       VARCHAR(32)   NOT NULL,
    dedupe_key       VARCHAR(160)  NOT NULL,
    app_code         VARCHAR(32)   NULL,
    subject_ref      VARCHAR(128)  NULL,
    amount           NUMERIC(18,2) NULL,
    message          VARCHAR(500)  NOT NULL,
    status           VARCHAR(16)   NOT NULL,
    created_at       TIMESTAMPTZ   NOT NULL,
    notified_at      TIMESTAMPTZ   NULL,
    acknowledged_by  VARCHAR(80)   NULL,
    acknowledged_at  TIMESTAMPTZ   NULL,
    CONSTRAINT ck_wallet_alert_status CHECK (status IN ('OPEN', 'ACKNOWLEDGED')),
    CONSTRAINT ck_wallet_alert_type CHECK (alert_type IN ('LOW_FLOAT', 'LARGE_TRANSFER', 'RECONCILIATION_MISMATCH', 'EVENTS_UNDELIVERED'))
);
CREATE UNIQUE INDEX uk_wallet_alert_dedupe ON wallet_alert (tenant_id, dedupe_key);
CREATE INDEX idx_wallet_alert_status ON wallet_alert (tenant_id, status, created_at DESC);
