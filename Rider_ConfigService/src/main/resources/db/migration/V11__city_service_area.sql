-- City = service area (docs/CITY_SERVICE_AREA_RADIUS_AND_FARES.md, section 7.1).
-- A city gets a geography so a pickup point can be mapped to it: a drawn boundary polygon, or (fallback) a circle of
-- service_radius_km around the centre. service_status is separate from active (row exists): LIVE takes bookings,
-- PAUSED temporarily not, COMING_SOON not yet. Every existing city stays LIVE, so nothing changes on deploy.
ALTER TABLE config_city ADD COLUMN IF NOT EXISTS tier varchar(20);
ALTER TABLE config_city ADD COLUMN IF NOT EXISTS center_lat numeric(9, 6);
ALTER TABLE config_city ADD COLUMN IF NOT EXISTS center_lng numeric(9, 6);
ALTER TABLE config_city ADD COLUMN IF NOT EXISTS service_radius_km numeric(6, 2);
-- JSON [[lat,lng],...], same format as Rider_PricingService geo_zones.polygon_coordinates
ALTER TABLE config_city ADD COLUMN IF NOT EXISTS boundary text;
ALTER TABLE config_city ADD COLUMN IF NOT EXISTS service_status varchar(20) NOT NULL DEFAULT 'LIVE';
-- Optional link to a Rider_FranchiseService location (CITY/TOWN); no foreign key across services.
ALTER TABLE config_city ADD COLUMN IF NOT EXISTS location_id varchar(64);

ALTER TABLE config_city DROP CONSTRAINT IF EXISTS ck_config_city_tier;
ALTER TABLE config_city ADD CONSTRAINT ck_config_city_tier
    CHECK (tier IS NULL OR tier IN ('METRO', 'TIER_2', 'TIER_3', 'TOWN'));
ALTER TABLE config_city DROP CONSTRAINT IF EXISTS ck_config_city_service_status;
ALTER TABLE config_city ADD CONSTRAINT ck_config_city_service_status
    CHECK (service_status IN ('LIVE', 'PAUSED', 'COMING_SOON'));
ALTER TABLE config_city DROP CONSTRAINT IF EXISTS ck_config_city_center;
ALTER TABLE config_city ADD CONSTRAINT ck_config_city_center
    CHECK ((center_lat IS NULL) = (center_lng IS NULL));

-- The service-area list is read per organization (own + shared), active cities only.
CREATE INDEX IF NOT EXISTS ix_config_city_tenant_active ON config_city (tenant_id, active);
