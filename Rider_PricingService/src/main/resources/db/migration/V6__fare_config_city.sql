-- V6: a rate card per city (design CITY_SERVICE_AREA_RADIUS_AND_FARES.md, section 7.6).
-- city_code NULL = the organization's default card (every existing row stays a default card).
-- One active card per (organization, city): activating a card deactivates only the other cards of the same
-- organization and the same city (enforced by FareConfigService in one transaction; a partial unique index is not
-- portable to the H2 test database). Lookup: city card -> default card -> code fallback.
ALTER TABLE fare_configs ADD COLUMN IF NOT EXISTS city_code VARCHAR(20);

CREATE INDEX IF NOT EXISTS ix_fare_configs_tenant_city_active ON fare_configs (tenant_id, city_code, active);
