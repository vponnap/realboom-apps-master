-- Backoff for wallet rides whose settlement failed: a ride is left out of the settlement job's query until
-- next_settlement_at, so rides that keep failing cannot hold back newer ones. NULL means due now.
-- idx_ride_requests_wallet_settlement (V9) stays as it is: the few rows it holds are filtered on these columns.
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS next_settlement_at TIMESTAMP;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS settlement_attempts INTEGER;
