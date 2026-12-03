-- V20: agent and franchise payouts (docs/FRANCHISE_PLAN.md step 9). A payout draws only the settled earnings (AGENT_EARNINGS or
-- FRANCHISE_EARNINGS; pending earnings sit in other accounts), is reviewed by a second person through Rider_WorkflowService, and on
-- approval an EARNINGS_PAYOUT journal moves the money to SYS_PAYOUT_CLEARING; a payout the bank returns is put back by an
-- EARNINGS_PAYOUT_RETURN journal. The request row tracks the life of the payout; the money only ever moves through journals.
-- Every row belongs to one organization (tenant_id) and every query filters on it. Nothing existing is read, changed or deleted.

CREATE TABLE earnings_payout (
    id                UUID          PRIMARY KEY,
    tenant_id         VARCHAR(64)   NOT NULL,
    owner_type        VARCHAR(16)   NOT NULL,
    owner_id          VARCHAR(64)   NOT NULL,
    app_code          VARCHAR(32)   NOT NULL,
    amount            NUMERIC(18,2) NOT NULL,
    amount_currency   VARCHAR(3)    NOT NULL,
    status            VARCHAR(20)   NOT NULL,
    requested_by      VARCHAR(80)   NOT NULL,
    idempotency_key   VARCHAR(140)  NOT NULL,
    request_hash      VARCHAR(64)   NOT NULL,
    note              VARCHAR(500)  NULL,
    change_request_id VARCHAR(64)   NULL,
    approved_by       VARCHAR(80)   NULL,
    payout_journal_id UUID          NULL REFERENCES journal (id),
    return_journal_id UUID          NULL REFERENCES journal (id),
    bank_reference    VARCHAR(128)  NULL,
    status_reason     VARCHAR(500)  NULL,
    created_at        TIMESTAMPTZ   NOT NULL,
    updated_at        TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_earnings_payout_owner_type CHECK (owner_type IN ('AGENT', 'FRANCHISE')),
    CONSTRAINT ck_earnings_payout_status CHECK (status IN ('PENDING_APPROVAL', 'APPROVED', 'PAID', 'RETURNED', 'REJECTED')),
    CONSTRAINT ck_earnings_payout_amount CHECK (amount > 0)
);
-- A double submit under the same key is the same payout.
CREATE UNIQUE INDEX uk_earnings_payout_key ON earnings_payout (tenant_id, requested_by, idempotency_key);
CREATE INDEX idx_earnings_payout_owner ON earnings_payout (tenant_id, owner_type, owner_id, created_at DESC);
CREATE INDEX idx_earnings_payout_status ON earnings_payout (tenant_id, status, created_at DESC);

-- One payout journal, and one return, per payout id (reference_id): the last line of defence behind the idempotency key.
CREATE UNIQUE INDEX uk_journal_earnings_payout_ref
    ON journal (tenant_id, journal_type, reference_id)
    WHERE journal_type IN ('EARNINGS_PAYOUT', 'EARNINGS_PAYOUT_RETURN');
