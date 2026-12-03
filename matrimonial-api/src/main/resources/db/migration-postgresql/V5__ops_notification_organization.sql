-- The organization whose member caused an ops notification, so only that organization's staff see it. Older rows have none.
-- (The MySQL set has the same change as V40.)
ALTER TABLE ops_notifications ADD COLUMN IF NOT EXISTS tenant_id varchar(64) NULL;
CREATE INDEX IF NOT EXISTS idx_ops_notifications_tenant ON ops_notifications (tenant_id);
