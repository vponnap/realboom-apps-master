-- One REFUND_CREDIT per refund id in an organization. The idempotency key already makes a repeat of the same call a
-- replay; this is the last line of defence against the same refund being credited again under a different key (the
-- journal's reference_id holds the refund id). A reversed credit keeps its slot on purpose: a refund that was credited
-- once is never credited a second time by accident; an admin corrects it with a grant. Nothing is read, changed or
-- deleted by this migration.
CREATE UNIQUE INDEX uk_journal_refund_credit_ref
    ON journal (tenant_id, journal_type, reference_id)
    WHERE journal_type = 'REFUND_CREDIT';
