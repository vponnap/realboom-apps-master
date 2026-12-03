-- OPENING_BALANCE and REFUND_CREDIT journals (new journal types, new lot source types, new per-app system accounts
-- SYS_OPENING_BALANCE and SYS_REFUND_CLEARING). journal_type, source_type and account_type are free-text columns and the
-- system accounts are created on first use, so no data change is needed for them.
--
-- Last line of defence against moving a user's old balance in twice: at most one POSTED OPENING_BALANCE per user and app
-- in an organization. The application checks this first (409 IDEMPOTENCY_CONFLICT); a reversed one (status REVERSED)
-- frees the slot so an admin can correct a wrong amount. Nothing is read, changed or deleted by this migration.
CREATE UNIQUE INDEX uk_journal_opening_balance
    ON journal (tenant_id, subject_user_id, app_code)
    WHERE journal_type = 'OPENING_BALANCE' AND status = 'POSTED';
