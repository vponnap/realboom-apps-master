-- V21: cash and UPI are both "pay the driver directly" (docs/DRIVER_FRANCHISE_SUBSCRIPTION_PLAN.md, D12-D13).
-- How the driver collected a direct-collection ride's fare (CASH, or UPI to the driver's own UPI id), set when the driver
-- confirms it; null for wallet and gateway rides and for rides confirmed before this column. The sale posting carries it as
-- payment.channel, and Rider_PaymentService keeps a CAPTURED payment record of the collection.
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS collection_channel VARCHAR(8);
-- The ride row is the work queue of that payment record, as for the sale ledger: a collected ride with no
-- collection_recorded_at is not recorded in Rider_PaymentService yet, so a payment-service outage only delays it.
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS collection_recorded_at TIMESTAMP;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS collection_record_attempts INTEGER;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS next_collection_record_at TIMESTAMP;
-- The recording job reads only collections not recorded yet; the condition is repeated literally in the query so it can use this.
CREATE INDEX IF NOT EXISTS idx_ride_requests_collection_unrecorded ON ride_requests (created_at, id)
    WHERE collection_channel IS NOT NULL AND collection_recorded_at IS NULL;
