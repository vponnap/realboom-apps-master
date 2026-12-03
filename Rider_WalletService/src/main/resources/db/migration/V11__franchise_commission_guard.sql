-- One FRANCHISE_COMMISSION per franchise ledger event in an organization. The idempotency key already makes a repeat of the
-- same call a replay; this is the last line of defence against the same event being credited again under a different key
-- (the journal's reference_id holds the event id). journal_type and source_type are free-text columns, so a new journal type
-- and lot source type need no other change. Nothing is read, changed or deleted by this migration.
CREATE UNIQUE INDEX uk_journal_franchise_commission_ref
    ON journal (tenant_id, journal_type, reference_id)
    WHERE journal_type = 'FRANCHISE_COMMISSION';
