-- City the ride's pickup point is in (code of the operating city from Rider_ConfigService, resolved at booking), and the
-- long-pickup fee added to the estimated fare when the assigned driver is far away. Both null for older rides and when
-- the city is unknown or no fee applies.
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS city_code VARCHAR(20);
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS long_pickup_fee NUMERIC(12, 2);
CREATE INDEX IF NOT EXISTS idx_ride_requests_tenant_city ON ride_requests (tenant_id, city_code);
