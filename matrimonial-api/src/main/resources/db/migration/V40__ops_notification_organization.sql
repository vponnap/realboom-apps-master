-- The organization whose member caused an ops notification, so only that organization's staff see it. Older rows have none.
ALTER TABLE ops_notifications ADD COLUMN tenant_id VARCHAR(64) NULL;
CREATE INDEX idx_ops_notifications_tenant ON ops_notifications (tenant_id);
