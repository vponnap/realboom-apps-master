-- V18: franchise accounts (docs/FRANCHISE_PLAN.md step 7, decision D5). A sale's OWNER share sent as partyType=FRANCHISE is booked
-- to FRANCHISE_EARNINGS, an account owned by the franchise itself (owner_type FRANCHISE, owner_id = the franchise id), created on
-- the first posting, one per franchise per organization (uk_ledger_account_owner already includes tenant_id). account_type is a
-- free-text column, so FRANCHISE_EARNINGS and the pending twins of V19 (CUSTOMER_WALLET_PENDING, AGENT_EARNINGS_PENDING,
-- FRANCHISE_EARNINGS_PENDING, DRIVER_EARNINGS_PENDING) need no change of their own. Nothing is read, changed or deleted here.

-- The owner type check lists FRANCHISE too.
ALTER TABLE ledger_account DROP CONSTRAINT ck_ledger_account_owner_type;
ALTER TABLE ledger_account ADD CONSTRAINT ck_ledger_account_owner_type
    CHECK (owner_type IN ('CUSTOMER', 'AGENT', 'SYSTEM', 'FRANCHISE'));

-- A franchise's balances can never go negative, like a customer's (the application checks first; this is the last line of defence).
ALTER TABLE ledger_account ADD CONSTRAINT ck_ledger_account_franchise_non_negative
    CHECK (owner_type <> 'FRANCHISE' OR balance >= 0);
