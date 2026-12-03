-- The organization that owns a subscription plan (the MySQL set has the same change as V42); existing plans stay shared.
ALTER TABLE subscription_plans ADD COLUMN IF NOT EXISTS tenant_id varchar(64) NULL;
CREATE INDEX IF NOT EXISTS idx_subscription_plans_tenant ON subscription_plans (tenant_id);
