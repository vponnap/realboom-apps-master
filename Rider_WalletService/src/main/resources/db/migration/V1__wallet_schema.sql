-- RealBoom wallet & double-entry ledger (docs/WALLET_LEDGER_SERVICE_DESIGN.md section 5).
-- Money is NUMERIC(18,2); every timestamp is TIMESTAMPTZ (UTC instants written by the service's Clock).
-- CHECK and unique constraints are the last line of defence: the application validates first.

-- 5.1 Apps allowed to use the wallet (codes match the UAM application codes).
CREATE TABLE wallet_app (
    app_code     VARCHAR(32)  PRIMARY KEY,
    display_name VARCHAR(100) NOT NULL,
    enabled      BOOLEAN      NOT NULL DEFAULT TRUE,
    can_issue    BOOLEAN      NOT NULL DEFAULT TRUE,
    can_consume  BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    version      BIGINT       NOT NULL DEFAULT 0
);

INSERT INTO wallet_app (app_code, display_name, enabled, can_issue, can_consume) VALUES
    ('MATRIMONY', 'Matrimony', TRUE, TRUE, TRUE),
    ('BESTRIDE',  'BestRide',  TRUE, TRUE, TRUE),
    -- Food is not on UAM yet (design section 13 Q5): it may issue but not consume until it is.
    ('FOOD',      'Food',      TRUE, TRUE, FALSE);

-- 5.2 Ledger accounts. One pooled account per party and account type; per-app only for SYSTEM accounts.
CREATE TABLE ledger_account (
    id           UUID          PRIMARY KEY,
    account_no   VARCHAR(32)   NOT NULL,
    owner_type   VARCHAR(16)   NOT NULL,
    owner_id     VARCHAR(64)   NOT NULL,
    account_type VARCHAR(32)   NOT NULL,
    app_code     VARCHAR(32)   NULL REFERENCES wallet_app (app_code),
    tenant_id    VARCHAR(64)   NOT NULL,
    normal_side  VARCHAR(6)    NOT NULL,
    balance      NUMERIC(18,2) NOT NULL DEFAULT 0,
    credit_limit NUMERIC(18,2) NOT NULL DEFAULT 0,
    status       VARCHAR(16)   NOT NULL DEFAULT 'ACTIVE',
    version      BIGINT        NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ   NOT NULL,
    updated_at   TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uk_ledger_account_no UNIQUE (account_no),
    CONSTRAINT ck_ledger_account_owner_type CHECK (owner_type IN ('CUSTOMER', 'AGENT', 'SYSTEM')),
    CONSTRAINT ck_ledger_account_normal_side CHECK (normal_side IN ('DEBIT', 'CREDIT')),
    CONSTRAINT ck_ledger_account_status CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED')),
    CONSTRAINT ck_ledger_account_credit_limit CHECK (credit_limit >= 0),
    -- Customers can never go negative; an agent float may go down to -credit_limit.
    CONSTRAINT ck_ledger_account_customer_non_negative CHECK (owner_type <> 'CUSTOMER' OR balance >= 0),
    CONSTRAINT ck_ledger_account_agent_limit CHECK (owner_type <> 'AGENT' OR balance >= -credit_limit)
);
CREATE UNIQUE INDEX uk_ledger_account_owner
    ON ledger_account (tenant_id, owner_type, owner_id, account_type, COALESCE(app_code, ''));
CREATE INDEX idx_ledger_account_type_status ON ledger_account (tenant_id, account_type, status);
CREATE INDEX idx_ledger_account_owner_id ON ledger_account (tenant_id, owner_id);

-- 5.3 Journals: one business transaction each. Immutable once posted except status POSTED -> REVERSED.
CREATE TABLE journal (
    id                     UUID          PRIMARY KEY,
    tenant_id              VARCHAR(64)   NOT NULL,
    journal_type           VARCHAR(32)   NOT NULL,
    idempotency_scope      VARCHAR(80)   NOT NULL,
    idempotency_key        VARCHAR(140)  NOT NULL,
    request_hash           VARCHAR(64)   NOT NULL,
    app_code               VARCHAR(32)   NOT NULL,
    initiated_by_user_id   VARCHAR(80)   NOT NULL,
    initiated_by_role      VARCHAR(64)   NOT NULL,
    subject_user_id        VARCHAR(64)   NULL,
    reference_type         VARCHAR(64)   NULL,
    reference_id           VARCHAR(128)  NULL,
    status                 VARCHAR(16)   NOT NULL,
    reversal_of_journal_id UUID          NULL REFERENCES journal (id),
    related_journal_id     UUID          NULL REFERENCES journal (id),
    correlation_id         VARCHAR(100)  NULL,
    description            VARCHAR(500)  NULL,
    metadata               JSONB         NULL,
    total_amount           NUMERIC(18,2) NOT NULL,
    posted_at              TIMESTAMPTZ   NOT NULL,
    version                BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uk_journal_idempotency UNIQUE (tenant_id, idempotency_scope, idempotency_key),
    CONSTRAINT ck_journal_status CHECK (status IN ('POSTED', 'REVERSED')),
    CONSTRAINT ck_journal_total_positive CHECK (total_amount > 0)
);
-- A journal can be reversed at most once.
CREATE UNIQUE INDEX uk_journal_reversal_of ON journal (reversal_of_journal_id) WHERE reversal_of_journal_id IS NOT NULL;
CREATE INDEX idx_journal_tenant_posted ON journal (tenant_id, posted_at DESC, id DESC);
CREATE INDEX idx_journal_subject_posted ON journal (tenant_id, subject_user_id, posted_at DESC);
CREATE INDEX idx_journal_type_posted ON journal (tenant_id, journal_type, posted_at DESC);
CREATE INDEX idx_journal_initiator_type ON journal (tenant_id, initiated_by_user_id, journal_type, posted_at);
CREATE INDEX idx_journal_related ON journal (related_journal_id);

-- 5.4 Ledger entries (append-only; a trigger rejects UPDATE and DELETE).
CREATE TABLE ledger_entry (
    id            UUID          PRIMARY KEY,
    journal_id    UUID          NOT NULL REFERENCES journal (id),
    account_id    UUID          NOT NULL REFERENCES ledger_account (id),
    direction     VARCHAR(6)    NOT NULL,
    amount        NUMERIC(18,2) NOT NULL,
    app_code      VARCHAR(32)   NOT NULL,
    balance_after NUMERIC(18,2) NOT NULL,
    posted_at     TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_ledger_entry_amount CHECK (amount > 0),
    CONSTRAINT ck_ledger_entry_direction CHECK (direction IN ('DEBIT', 'CREDIT'))
);
CREATE INDEX idx_ledger_entry_account_posted ON ledger_entry (account_id, posted_at DESC, id DESC);
CREATE INDEX idx_ledger_entry_account_app_dir ON ledger_entry (account_id, app_code, direction, posted_at DESC);
CREATE INDEX idx_ledger_entry_journal ON ledger_entry (journal_id);

CREATE FUNCTION ledger_entry_append_only() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'ledger_entry is append-only: corrections are made with REVERSAL journals';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_ledger_entry_append_only
    BEFORE UPDATE OR DELETE ON ledger_entry
    FOR EACH ROW EXECUTE FUNCTION ledger_entry_append_only();

-- 5.5 Credit lots: batches of credits that landed in a customer wallet, drawn down FIFO.
CREATE TABLE credit_lot (
    id                  UUID          PRIMARY KEY,
    seq                 BIGINT        GENERATED ALWAYS AS IDENTITY,
    customer_account_id UUID          NOT NULL REFERENCES ledger_account (id),
    source_journal_id   UUID          NOT NULL REFERENCES journal (id),
    source_app_code     VARCHAR(32)   NOT NULL,
    source_type         VARCHAR(32)   NOT NULL,
    source_agent_id     VARCHAR(64)   NULL,
    original_amount     NUMERIC(18,2) NOT NULL,
    remaining_amount    NUMERIC(18,2) NOT NULL,
    expires_at          TIMESTAMPTZ   NULL,
    version             BIGINT        NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ   NOT NULL,
    updated_at          TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_credit_lot_original CHECK (original_amount > 0),
    CONSTRAINT ck_credit_lot_remaining CHECK (remaining_amount >= 0 AND remaining_amount <= original_amount)
);
CREATE INDEX idx_credit_lot_fifo ON credit_lot (customer_account_id, (remaining_amount > 0), created_at, seq);
CREATE INDEX idx_credit_lot_source_journal ON credit_lot (source_journal_id);

-- 5.6 Lot allocations: which lot paid for which consumption (basis of inter-app settlement).
-- HELD = reserved by an open hold, ALLOCATED = consumed, RELEASED = given back to the lot.
CREATE TABLE lot_allocation (
    id                 UUID          PRIMARY KEY,
    seq                BIGINT        GENERATED ALWAYS AS IDENTITY,
    consume_journal_id UUID          NOT NULL REFERENCES journal (id),
    lot_id             UUID          NOT NULL REFERENCES credit_lot (id),
    hold_id            UUID          NULL,
    amount             NUMERIC(18,2) NOT NULL,
    refunded_amount    NUMERIC(18,2) NOT NULL DEFAULT 0,
    consuming_app_code VARCHAR(32)   NOT NULL,
    status             VARCHAR(16)   NOT NULL,
    created_at         TIMESTAMPTZ   NOT NULL,
    updated_at         TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_lot_allocation_amount CHECK (amount > 0),
    CONSTRAINT ck_lot_allocation_refunded CHECK (refunded_amount >= 0 AND refunded_amount <= amount),
    CONSTRAINT ck_lot_allocation_status CHECK (status IN ('HELD', 'ALLOCATED', 'RELEASED'))
);
CREATE INDEX idx_lot_allocation_journal ON lot_allocation (consume_journal_id);
CREATE INDEX idx_lot_allocation_lot ON lot_allocation (lot_id);
CREATE INDEX idx_lot_allocation_hold ON lot_allocation (hold_id) WHERE hold_id IS NOT NULL;
CREATE INDEX idx_lot_allocation_settlement ON lot_allocation (status, consuming_app_code, created_at);

-- 5.7 Holds (reservations for consumptions whose final amount is not known yet).
CREATE TABLE wallet_hold (
    id                  UUID          PRIMARY KEY,
    tenant_id           VARCHAR(64)   NOT NULL,
    customer_account_id UUID          NOT NULL REFERENCES ledger_account (id),
    user_id             VARCHAR(64)   NOT NULL,
    app_code            VARCHAR(32)   NOT NULL,
    reference_type      VARCHAR(64)   NOT NULL,
    reference_id        VARCHAR(128)  NOT NULL,
    amount              NUMERIC(18,2) NOT NULL,
    captured_amount     NUMERIC(18,2) NOT NULL DEFAULT 0,
    status              VARCHAR(16)   NOT NULL,
    expires_at          TIMESTAMPTZ   NOT NULL,
    hold_journal_id     UUID          NOT NULL REFERENCES journal (id),
    close_journal_id    UUID          NULL REFERENCES journal (id),
    version             BIGINT        NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ   NOT NULL,
    updated_at          TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_wallet_hold_amount CHECK (amount > 0),
    CONSTRAINT ck_wallet_hold_captured CHECK (captured_amount >= 0 AND captured_amount <= amount),
    CONSTRAINT ck_wallet_hold_status CHECK (status IN ('OPEN', 'CAPTURED', 'RELEASED'))
);
CREATE INDEX idx_wallet_hold_expiry ON wallet_hold (status, expires_at);
CREATE INDEX idx_wallet_hold_journal ON wallet_hold (hold_journal_id);
CREATE INDEX idx_wallet_hold_close_journal ON wallet_hold (close_journal_id);

-- 5.8 Per-app debit/credit projection, updated in the posting transaction.
CREATE TABLE app_ledger_summary (
    account_id    UUID          NOT NULL REFERENCES ledger_account (id),
    app_code      VARCHAR(32)   NOT NULL,
    total_credit  NUMERIC(18,2) NOT NULL DEFAULT 0,
    total_debit   NUMERIC(18,2) NOT NULL DEFAULT 0,
    last_entry_at TIMESTAMPTZ   NULL,
    version       BIGINT        NOT NULL DEFAULT 0,
    PRIMARY KEY (account_id, app_code)
);

-- 5.9 Agent to customer attribution. At most one ACTIVE link per customer.
CREATE TABLE agent_customer_link (
    id               UUID         PRIMARY KEY,
    tenant_id        VARCHAR(64)  NOT NULL,
    customer_user_id VARCHAR(64)  NOT NULL,
    agent_user_id    VARCHAR(64)  NOT NULL,
    app_code         VARCHAR(32)  NOT NULL,
    source           VARCHAR(32)  NOT NULL,
    status           VARCHAR(16)  NOT NULL,
    linked_at        TIMESTAMPTZ  NOT NULL,
    ended_at         TIMESTAMPTZ  NULL,
    ended_by         VARCHAR(80)  NULL,
    CONSTRAINT ck_agent_link_status CHECK (status IN ('ACTIVE', 'ENDED')),
    CONSTRAINT ck_agent_link_source CHECK (source IN ('MATRIMONY_REFERRAL', 'AGENT_CREATED_CUSTOMER', 'AGENT_LOAD', 'ADMIN'))
);
CREATE UNIQUE INDEX uk_agent_link_one_active ON agent_customer_link (tenant_id, customer_user_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_agent_link_agent ON agent_customer_link (tenant_id, agent_user_id, status, linked_at DESC);
CREATE INDEX idx_agent_link_customer ON agent_customer_link (tenant_id, customer_user_id, linked_at DESC);

-- 5.10 Commission rules. The rule in force is copied into the AGENT_COMMISSION journal metadata.
CREATE TABLE commission_rule (
    id             UUID          PRIMARY KEY,
    app_code       VARCHAR(32)   NOT NULL REFERENCES wallet_app (app_code),
    trigger_type   VARCHAR(32)   NOT NULL,
    rate_type      VARCHAR(16)   NOT NULL,
    value          NUMERIC(9,4)  NOT NULL,
    max_per_event  NUMERIC(18,2) NULL,
    active         BOOLEAN       NOT NULL DEFAULT TRUE,
    effective_from TIMESTAMPTZ   NOT NULL,
    effective_to   TIMESTAMPTZ   NULL,
    version        BIGINT        NOT NULL DEFAULT 0,
    updated_by     VARCHAR(80)   NULL,
    created_at     TIMESTAMPTZ   NOT NULL,
    updated_at     TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_commission_rule_trigger CHECK (trigger_type IN ('CUSTOMER_CONSUME', 'CUSTOMER_PURCHASE', 'CUSTOMER_ACTIVATION')),
    CONSTRAINT ck_commission_rule_rate_type CHECK (rate_type IN ('PERCENT', 'FLAT')),
    CONSTRAINT ck_commission_rule_value CHECK (value > 0),
    CONSTRAINT ck_commission_rule_max CHECK (max_per_event IS NULL OR max_per_event > 0),
    CONSTRAINT ck_commission_rule_window CHECK (effective_to IS NULL OR effective_to > effective_from)
);
CREATE INDEX idx_commission_rule_lookup ON commission_rule (app_code, trigger_type, active, effective_from DESC);

-- 5.11 Infrastructure.
CREATE TABLE wallet_outbox (
    id           UUID         PRIMARY KEY,
    event_type   VARCHAR(64)  NOT NULL,
    aggregate_id VARCHAR(64)  NOT NULL,
    message_key  VARCHAR(80)  NULL,
    payload      JSONB        NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    attempts     INTEGER      NOT NULL DEFAULT 0,
    last_error   VARCHAR(300) NULL,
    created_at   TIMESTAMPTZ  NOT NULL,
    sent_at      TIMESTAMPTZ  NULL,
    CONSTRAINT ck_wallet_outbox_status CHECK (status IN ('PENDING', 'SENT', 'FAILED'))
);
CREATE INDEX idx_wallet_outbox_pending ON wallet_outbox (status, created_at);

-- Database lease used by SchedulerLock so a periodic job runs on ONE instance at a time.
CREATE TABLE scheduler_lock (
    name         VARCHAR(100) PRIMARY KEY,
    holder       VARCHAR(100) NOT NULL,
    locked_until TIMESTAMPTZ  NOT NULL
);

CREATE TABLE reconciliation_run (
    id               UUID        PRIMARY KEY,
    started_at       TIMESTAMPTZ NOT NULL,
    finished_at      TIMESTAMPTZ NULL,
    status           VARCHAR(16) NOT NULL,
    accounts_checked INTEGER     NOT NULL DEFAULT 0,
    mismatch_count   INTEGER     NOT NULL DEFAULT 0,
    mismatches       JSONB       NOT NULL DEFAULT '[]'::jsonb,
    CONSTRAINT ck_reconciliation_status CHECK (status IN ('RUNNING', 'PASSED', 'FAILED'))
);
CREATE INDEX idx_reconciliation_started ON reconciliation_run (started_at DESC, id DESC);
