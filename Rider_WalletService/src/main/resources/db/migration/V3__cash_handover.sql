-- A staff member asks to hand over cash they collected; an administrator confirms (which posts the OFFLINE_SETTLEMENT)
-- or rejects. PENDING requests count against what the person holds, so they can never ask for more than they have.

CREATE TABLE cash_handover (
    id                 UUID          PRIMARY KEY,
    tenant_id          VARCHAR(64)   NOT NULL,
    collector_user_id  VARCHAR(80)   NOT NULL,
    amount             NUMERIC(18,2) NOT NULL,
    note               VARCHAR(500)  NULL,
    status             VARCHAR(16)   NOT NULL,
    request_key        VARCHAR(100)  NOT NULL,
    requested_at       TIMESTAMPTZ   NOT NULL,
    decided_by         VARCHAR(80)   NULL,
    decided_at         TIMESTAMPTZ   NULL,
    decision_note      VARCHAR(500)  NULL,
    app_code           VARCHAR(32)   NULL,
    journal_id         UUID          NULL,
    CONSTRAINT ck_cash_handover_status CHECK (status IN ('PENDING', 'CONFIRMED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_cash_handover_amount CHECK (amount > 0)
);
CREATE UNIQUE INDEX uk_cash_handover_key ON cash_handover (tenant_id, collector_user_id, request_key);
CREATE INDEX idx_cash_handover_status ON cash_handover (tenant_id, status, requested_at DESC);
CREATE INDEX idx_cash_handover_collector ON cash_handover (tenant_id, collector_user_id, requested_at DESC);
