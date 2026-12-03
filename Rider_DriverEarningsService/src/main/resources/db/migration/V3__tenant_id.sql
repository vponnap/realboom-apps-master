-- V3: the organization each driver payout / incentive belongs to (the caller's session organization when it was created).
-- NULL for every existing row (stored before organizations): such a row stays visible to every caller until it is
-- backfilled with its organization, e.g.  UPDATE driver_payouts SET tenant_id = '<org id>' WHERE tenant_id IS NULL;
ALTER TABLE driver_payouts ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
ALTER TABLE driver_incentives ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
CREATE INDEX IF NOT EXISTS idx_driver_payouts_tenant ON driver_payouts(tenant_id);
CREATE INDEX IF NOT EXISTS idx_driver_incentives_tenant ON driver_incentives(tenant_id);
