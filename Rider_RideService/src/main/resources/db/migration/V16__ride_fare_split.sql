-- How a completed ride's fare divides (docs/OPERATING_MODEL_DESIGN.md, section 6): the platform's fee and the driver's share,
-- fixed once per ride from the commission plan in force (or the fixed fee while the central rule is off), with the plan that
-- decided it. Wallet settlement, Payment's record and the driver's earnings all read these, so the three never disagree.
-- Null for rides not completed yet and for older rides until the background job fills them in. Never changed once set.
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS platform_fee NUMERIC(14, 2);
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS driver_share NUMERIC(14, 2);
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS fee_plan_id VARCHAR(64);
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS fee_plan_version INTEGER;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS fee_fixed_at TIMESTAMP;
-- The job that fills in missing splits reads only finished rides without one; the statuses are literals so the query can use it.
CREATE INDEX IF NOT EXISTS idx_ride_requests_split_missing ON ride_requests (created_at, id)
    WHERE driver_share IS NULL AND status IN ('PAYMENT_PENDING', 'PAYMENT_COMPLETED', 'CLOSED');
-- A driver's earnings add up their rides' shares.
CREATE INDEX IF NOT EXISTS idx_ride_requests_driver_completed ON ride_requests (driver_id, status, created_at);
