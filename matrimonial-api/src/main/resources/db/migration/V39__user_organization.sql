-- The organization a member belongs to (the tenantId of their UAM session), so members only meet members of their own
-- organization. Filled when the member is next seen; rows not seen yet have none.
ALTER TABLE users ADD COLUMN tenant_id VARCHAR(64) NULL;
CREATE INDEX idx_users_tenant ON users (tenant_id);
