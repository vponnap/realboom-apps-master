-- Disputes: a question about a posting or a person's balance, raised by one administrator and resolved by another. A
-- resolution is one of: rejected (no money moves), reversed (the disputed posting is reversed), or written off (cash a staff
-- member holds is removed from their books as a loss).

CREATE TABLE wallet_dispute (
    id                    UUID          PRIMARY KEY,
    tenant_id             VARCHAR(64)   NOT NULL,
    journal_id            UUID          NULL,
    subject_user_id       VARCHAR(80)   NULL,
    amount                NUMERIC(18,2) NULL,
    reason                VARCHAR(500)  NOT NULL,
    status                VARCHAR(16)   NOT NULL,
    outcome               VARCHAR(16)   NULL,
    outcome_note          VARCHAR(500)  NULL,
    raised_by             VARCHAR(80)   NOT NULL,
    raised_at             TIMESTAMPTZ   NOT NULL,
    request_key           VARCHAR(100)  NOT NULL,
    resolved_by           VARCHAR(80)   NULL,
    resolved_at           TIMESTAMPTZ   NULL,
    resolution_journal_id UUID          NULL,
    CONSTRAINT ck_wallet_dispute_status CHECK (status IN ('OPEN', 'RESOLVED')),
    CONSTRAINT ck_wallet_dispute_outcome CHECK (outcome IS NULL OR outcome IN ('REJECTED', 'REVERSED', 'WRITTEN_OFF')),
    CONSTRAINT ck_wallet_dispute_amount CHECK (amount IS NULL OR amount > 0)
);
CREATE UNIQUE INDEX uk_wallet_dispute_key ON wallet_dispute (tenant_id, raised_by, request_key);
CREATE INDEX idx_wallet_dispute_status ON wallet_dispute (tenant_id, status, raised_at DESC);
