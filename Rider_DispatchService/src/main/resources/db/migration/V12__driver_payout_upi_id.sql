-- V12: a driver's own UPI id (VPA, e.g. ravi.kumar@okhdfc) on the payout account, so a cash ride's QR code can pay the
-- driver directly. Optional: drivers who never set one have none. Stored lower-case. Adding a nullable column without a
-- default is a metadata-only change in PostgreSQL; no row is touched.
ALTER TABLE driver_payout_accounts ADD COLUMN IF NOT EXISTS upi_id VARCHAR(100) NULL;
