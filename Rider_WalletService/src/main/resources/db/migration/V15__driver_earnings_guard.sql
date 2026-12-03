-- Driver earnings and dues (docs/OPERATING_MODEL_DESIGN.md, section 6). The idempotency key already makes a repeat of the same
-- call a replay; these are the last line of defence against one ride's sale, or one payout, being booked twice under different
-- keys (reference_id holds the ride id or the payout id). journal_type and the account types are free-text columns, so the new
-- journal types (RIDE_CASH_SALE, RIDE_GATEWAY_SALE, DRIVER_PAYOUT, DRIVER_PAYOUT_RETURN) and accounts (DRIVER_EARNINGS,
-- DRIVER_DUES, SYS_GATEWAY_CLEARING, SYS_PAYOUT_CLEARING) need no other change. Nothing is read, changed or deleted here.
CREATE UNIQUE INDEX uk_journal_ride_sale_ref
    ON journal (tenant_id, reference_id)
    WHERE journal_type IN ('RIDE_CASH_SALE', 'RIDE_GATEWAY_SALE') AND status = 'POSTED';
CREATE UNIQUE INDEX uk_journal_driver_payout_ref
    ON journal (tenant_id, journal_type, reference_id)
    WHERE journal_type IN ('DRIVER_PAYOUT', 'DRIVER_PAYOUT_RETURN');
