-- Closing a period freezes it: its summary is stored once, and a posting made in it can no longer be reversed (a reversal
-- would change numbers that were already reported). One row per organization and closing date.

CREATE TABLE wallet_period_close (
    id          UUID         PRIMARY KEY,
    tenant_id   VARCHAR(64)  NOT NULL,
    period_end  DATE         NOT NULL,
    closed_by   VARCHAR(80)  NOT NULL,
    closed_at   TIMESTAMPTZ  NOT NULL,
    note        VARCHAR(500) NULL,
    summary     JSONB        NOT NULL DEFAULT '[]'::jsonb
);
CREATE UNIQUE INDEX uk_wallet_period_close ON wallet_period_close (tenant_id, period_end);
