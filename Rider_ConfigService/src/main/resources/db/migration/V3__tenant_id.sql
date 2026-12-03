-- V3: organizations (tenants).
-- Configuration and content rows get a NULLABLE tenant_id: NULL = shared by every organization; a value = that
-- organization's own row, which wins over the shared row for it. Existing rows stay shared (NULL).
-- config_value_history records which organization a change belonged to.
ALTER TABLE config_value ADD COLUMN IF NOT EXISTS tenant_id varchar(64);
ALTER TABLE config_value_history ADD COLUMN IF NOT EXISTS tenant_id varchar(64);
ALTER TABLE config_city ADD COLUMN IF NOT EXISTS tenant_id varchar(64);
ALTER TABLE config_banner ADD COLUMN IF NOT EXISTS tenant_id varchar(64);
ALTER TABLE config_faq ADD COLUMN IF NOT EXISTS tenant_id varchar(64);
ALTER TABLE config_app_version ADD COLUMN IF NOT EXISTS tenant_id varchar(64);

-- Uniqueness is now per organization: one row per (key, scope) among the shared rows and one per organization.
ALTER TABLE config_value DROP CONSTRAINT IF EXISTS uk_config_value_scope;
CREATE UNIQUE INDEX IF NOT EXISTS uk_config_value_scope_shared
    ON config_value (setting_key, scope_type, scope_id) WHERE tenant_id IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_config_value_scope_tenant
    ON config_value (setting_key, scope_type, scope_id, tenant_id) WHERE tenant_id IS NOT NULL;

ALTER TABLE config_city DROP CONSTRAINT IF EXISTS uk_config_city_code;
CREATE UNIQUE INDEX IF NOT EXISTS uk_config_city_code_shared ON config_city (code) WHERE tenant_id IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uk_config_city_code_tenant ON config_city (code, tenant_id) WHERE tenant_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS ix_config_value_tenant ON config_value (tenant_id);
CREATE INDEX IF NOT EXISTS ix_config_history_tenant ON config_value_history (setting_key, tenant_id);
CREATE INDEX IF NOT EXISTS ix_config_banner_tenant ON config_banner (tenant_id);
CREATE INDEX IF NOT EXISTS ix_config_faq_tenant ON config_faq (tenant_id);
CREATE INDEX IF NOT EXISTS ix_config_app_version_tenant ON config_app_version (tenant_id);
