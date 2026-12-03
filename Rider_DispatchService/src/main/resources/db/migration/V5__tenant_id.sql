-- Organization (tenant) ownership of dispatch searches, offers/assignments history and drivers. Nullable: rows created
-- before organizations existed stay visible to every organization until they are backfilled.
ALTER TABLE dispatch_search              ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(64);
ALTER TABLE driver_ride_request_events   ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(64);
ALTER TABLE drivers                      ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(64);

CREATE INDEX IF NOT EXISTS idx_dispatch_search_tenant ON dispatch_search (tenant_id);
CREATE INDEX IF NOT EXISTS idx_driver_ride_request_events_tenant_ride ON driver_ride_request_events (tenant_id, ride_id);
CREATE INDEX IF NOT EXISTS idx_drivers_tenant ON drivers (tenant_id);
