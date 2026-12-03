-- Organization (tenant) ownership of rides and their history. Nullable: rows created before organizations existed stay
-- visible to every organization until they are backfilled.
ALTER TABLE ride_requests          ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(64);
ALTER TABLE trip_history           ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(64);
ALTER TABLE ride_lifecycle_entries ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(64);
ALTER TABLE sos_alerts             ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(64);

CREATE INDEX IF NOT EXISTS idx_ride_requests_tenant_created ON ride_requests (tenant_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_trip_history_tenant ON trip_history (tenant_id);
CREATE INDEX IF NOT EXISTS idx_ride_lifecycle_entries_tenant ON ride_lifecycle_entries (tenant_id);
CREATE INDEX IF NOT EXISTS idx_sos_alerts_tenant ON sos_alerts (tenant_id);
