-- One sale journal per sale (docs/OPERATING_MODEL_DESIGN.md, section 6). The idempotency key already makes a repeat of the same
-- call a replay; this is the last line of defence against one sale being booked twice under different keys (reference_id holds
-- the sale's event id, reference_type its request type). A reversed sale frees the slot so a corrected one can be booked.
-- The new journal type, lot source and system accounts are free text and need no other change. Nothing is read, changed or
-- deleted here.
CREATE UNIQUE INDEX uk_journal_sale_ref
    ON journal (tenant_id, reference_id)
    WHERE journal_type = 'SALE' AND status = 'POSTED';
