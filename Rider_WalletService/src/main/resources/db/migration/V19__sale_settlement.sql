-- V19: settlement of sales (docs/FRANCHISE_PLAN.md step 8, decision D7). A SALE paid through the gateway or in cash is booked
-- PENDING: its earnings shares wait in pending twin accounts (*_PENDING, free-text account types) until a SALE_SETTLEMENT journal
-- moves them to the payable accounts (SETTLED) or the sale is reversed (CANCELLED). The ledger stays append-only: money only moves
-- through new journals; only these two journal columns change afterwards, as status does for a reversal.

ALTER TABLE journal
    ADD COLUMN settlement_status VARCHAR(16) NULL,
    ADD COLUMN settled_at        TIMESTAMPTZ NULL;
ALTER TABLE journal ADD CONSTRAINT ck_journal_settlement_status
    CHECK (settlement_status IS NULL OR settlement_status IN ('PENDING', 'SETTLED', 'CANCELLED'));

-- Every sale booked before this release credited its shares at once: it is SETTLED as of its posting.
UPDATE journal SET settlement_status = 'SETTLED', settled_at = posted_at WHERE journal_type = 'SALE' AND settlement_status IS NULL;

-- The stale-settlement report reads only the (few) PENDING sales.
CREATE INDEX idx_journal_pending_settlement ON journal (posted_at) WHERE settlement_status = 'PENDING';

-- One settlement per sale: the last line of defence behind the status check made under the account locks.
CREATE UNIQUE INDEX uk_journal_sale_settlement ON journal (related_journal_id) WHERE journal_type = 'SALE_SETTLEMENT';

-- Sales waiting for their money too long raise a wallet alert.
ALTER TABLE wallet_alert DROP CONSTRAINT ck_wallet_alert_type;
ALTER TABLE wallet_alert ADD CONSTRAINT ck_wallet_alert_type
    CHECK (alert_type IN ('LOW_FLOAT', 'LARGE_TRANSFER', 'RECONCILIATION_MISMATCH', 'EVENTS_UNDELIVERED', 'STALE_SETTLEMENT'));
