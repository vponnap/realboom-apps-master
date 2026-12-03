-- Who operates the ride, fixed at booking (docs/OPERATING_MODEL_DESIGN.md, section 4): ORGANIZATION for a DIRECT
-- organization (operator_id = the organization id) or FRANCHISE for the franchise covering the pickup city (operator_id = the
-- franchise id). Both null for older rides and when the operator was not decided. Never updated after booking, so a later
-- change of model or franchise never moves a booked ride. The index serves a franchise's or organization's own rides.
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS operator_type VARCHAR(20);
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS operator_id VARCHAR(64);
ALTER TABLE ride_requests DROP CONSTRAINT IF EXISTS ck_ride_requests_operator;
ALTER TABLE ride_requests ADD CONSTRAINT ck_ride_requests_operator CHECK (
    (operator_type IS NULL AND operator_id IS NULL)
    OR (operator_type IN ('ORGANIZATION', 'FRANCHISE') AND operator_id IS NOT NULL));
CREATE INDEX IF NOT EXISTS idx_ride_requests_tenant_operator ON ride_requests (tenant_id, operator_type, operator_id, created_at);
