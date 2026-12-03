-- One FRANCHISE_AGENT_ALLOCATION per franchise membership in an organization. The idempotency key already makes a repeat of
-- the same call a replay; this is the last line of defence against the same agent being credited their franchise's allocation
-- again under a different key (the journal's reference_id holds the membership id). journal_type, source_type and the account
-- type are free-text columns, so the new journal type, lot source and system account need no other change. Nothing is read,
-- changed or deleted by this migration.
CREATE UNIQUE INDEX uk_journal_franchise_agent_allocation_ref
    ON journal (tenant_id, journal_type, reference_id)
    WHERE journal_type = 'FRANCHISE_AGENT_ALLOCATION';
