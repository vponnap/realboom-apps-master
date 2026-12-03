-- V7: geo zones take part in pricing (design CITY_SERVICE_AREA_RADIUS_AND_FARES.md, section 7.6).
-- Every column has a default that keeps today's behaviour: a zone is of type OTHER, charges no fee, applies to every
-- vehicle type, allows pickups, has priority 0, no airport queue and no manual surge. Zones are applied to a fare only
-- when the pricing.zones.enabled setting is on for the city (off by default).
ALTER TABLE geo_zones ADD COLUMN IF NOT EXISTS zone_type VARCHAR(30) NOT NULL DEFAULT 'OTHER';
ALTER TABLE geo_zones ADD COLUMN IF NOT EXISTS pickup_fee NUMERIC(12,2) NOT NULL DEFAULT 0;
ALTER TABLE geo_zones ADD COLUMN IF NOT EXISTS drop_fee NUMERIC(12,2) NOT NULL DEFAULT 0;
-- Comma list of vehicle types (BIKE,AUTO,...); NULL or empty = every type.
ALTER TABLE geo_zones ADD COLUMN IF NOT EXISTS vehicle_types TEXT;
ALTER TABLE geo_zones ADD COLUMN IF NOT EXISTS pickup_allowed BOOLEAN NOT NULL DEFAULT TRUE;
-- Highest priority wins when zones overlap.
ALTER TABLE geo_zones ADD COLUMN IF NOT EXISTS priority INTEGER NOT NULL DEFAULT 0;
ALTER TABLE geo_zones ADD COLUMN IF NOT EXISTS queue_enabled BOOLEAN NOT NULL DEFAULT FALSE;
-- Manual zone surge set from the admin console (through Rider_AdminAPI); NULL = none. Expiry in UTC.
ALTER TABLE geo_zones ADD COLUMN IF NOT EXISTS surge_multiplier NUMERIC(6,2);
ALTER TABLE geo_zones ADD COLUMN IF NOT EXISTS surge_expires_at TIMESTAMP;
ALTER TABLE geo_zones ADD COLUMN IF NOT EXISTS surge_set_by VARCHAR(64);

CREATE INDEX IF NOT EXISTS ix_geo_zones_tenant_city_active ON geo_zones (tenant_id, city, active);
