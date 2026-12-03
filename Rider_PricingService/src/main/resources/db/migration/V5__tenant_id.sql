-- V5: organizations (tenants).
-- Catalog rows (fare configs with their surge settings, promo codes, geo zones) get a NULLABLE tenant_id:
-- NULL = shared by every organization; a value = that organization's own row, which wins over the shared one for it.
-- Promo redemptions are per organization (NULL for every existing row: legacy rows stay visible, backfill with e.g.
--   UPDATE promo_code_usages SET tenant_id = '<org id>' WHERE tenant_id IS NULL;).
ALTER TABLE fare_configs ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
ALTER TABLE promo_codes ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
ALTER TABLE geo_zones ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
ALTER TABLE promo_code_usages ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);

-- A promo code is now unique per organization, not globally. (Portable index: NULL tenant_ids compare as distinct, so
-- uniqueness among shared rows is not enforced by the database; lookups are by (code, tenant).)
ALTER TABLE promo_codes DROP CONSTRAINT IF EXISTS promo_codes_code_key;
CREATE UNIQUE INDEX IF NOT EXISTS ux_promo_codes_tenant_code ON promo_codes (tenant_id, code);

CREATE INDEX IF NOT EXISTS ix_fare_configs_tenant_active ON fare_configs (tenant_id, active);
CREATE INDEX IF NOT EXISTS ix_geo_zones_tenant ON geo_zones (tenant_id);
CREATE INDEX IF NOT EXISTS ix_promo_code_usages_tenant ON promo_code_usages (tenant_id);
