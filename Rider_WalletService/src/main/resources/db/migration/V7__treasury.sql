-- Organization treasury: a budget of credits an organization may still issue per app. It is opt-in: an app with no row here
-- is not limited. Where a row exists, an administrator's grant spends from it and is refused when it would go below zero.

CREATE TABLE wallet_treasury (
    tenant_id   VARCHAR(64)   NOT NULL,
    app_code    VARCHAR(32)   NOT NULL,
    balance     NUMERIC(18,2) NOT NULL,
    updated_at  TIMESTAMPTZ   NOT NULL,
    PRIMARY KEY (tenant_id, app_code),
    CONSTRAINT ck_wallet_treasury_balance CHECK (balance >= 0)
);

CREATE TABLE wallet_treasury_entry (
    id             UUID          PRIMARY KEY,
    tenant_id      VARCHAR(64)   NOT NULL,
    app_code       VARCHAR(32)   NOT NULL,
    kind           VARCHAR(16)   NOT NULL,
    amount         NUMERIC(18,2) NOT NULL,
    balance_after  NUMERIC(18,2) NOT NULL,
    actor          VARCHAR(80)   NOT NULL,
    note           VARCHAR(500)  NULL,
    reference      VARCHAR(140)  NOT NULL,
    created_at     TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_wallet_treasury_entry_kind CHECK (kind IN ('ALLOCATION', 'REMOVAL', 'ISSUE')),
    CONSTRAINT ck_wallet_treasury_entry_amount CHECK (amount > 0)
);
CREATE UNIQUE INDEX uk_wallet_treasury_entry_ref ON wallet_treasury_entry (tenant_id, kind, reference);
CREATE INDEX idx_wallet_treasury_entry ON wallet_treasury_entry (tenant_id, created_at DESC);
