-- V23: platform-funded promotion credits (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md D6, D7). A driver subscription is a SALE paid
-- from the driver's earnings (source EARNINGS: DRIVER_EARNINGS first, the rest to DRIVER_DUES); the next day the platform gives back
-- the cashback as a PROMOTION_CREDIT journal: Dr SYS_PROMOTION_EXPENSE[app] / Cr DRIVER_DUES (recovered first) / Cr DRIVER_EARNINGS.
-- The idempotency key already makes a repeat of the same call a replay; this index is the last line of defence against one cashback
-- being credited twice under different keys (reference_id holds the cashback's event id). A reversed credit frees the slot.
-- The new journal type, sale source and system account are free text and need no other change. Nothing is read, changed or deleted.
CREATE UNIQUE INDEX uk_journal_promotion_credit_ref
    ON journal (tenant_id, reference_type, reference_id)
    WHERE journal_type = 'PROMOTION_CREDIT' AND status = 'POSTED';
