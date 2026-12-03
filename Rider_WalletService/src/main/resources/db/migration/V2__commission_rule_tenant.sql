-- Commission rules belong to an organization. NULL = shared/legacy rule: it applies to every organization that has no
-- rule of its own for the same app and trigger, and only a platform (default-tenant) admin may change it.
ALTER TABLE commission_rule ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(64) NULL;
CREATE INDEX IF NOT EXISTS idx_commission_rule_tenant_lookup
    ON commission_rule (tenant_id, app_code, trigger_type, active, effective_from DESC);
