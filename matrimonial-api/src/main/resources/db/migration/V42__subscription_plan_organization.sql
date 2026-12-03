-- The organization that owns a subscription plan; plans that exist already stay shared (no organization).
ALTER TABLE subscription_plans ADD COLUMN tenant_id VARCHAR(64) NULL;
CREATE INDEX idx_subscription_plans_tenant ON subscription_plans (tenant_id);
