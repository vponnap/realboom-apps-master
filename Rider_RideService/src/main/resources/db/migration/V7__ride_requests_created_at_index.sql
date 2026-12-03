-- Admin rides list filtered only by a created-at date range (no status/customer/driver) sorts by
-- created_at DESC; the composite indexes from V1 all lead with another column and cannot serve it.
CREATE INDEX IF NOT EXISTS idx_ride_requests_created_at ON ride_requests (created_at DESC);
