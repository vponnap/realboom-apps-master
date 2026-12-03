-- The organization a member belongs to (the tenantId of their UAM session), so members only meet members of their own
-- organization. Filled when the member is next seen; rows not seen yet have none. (The MySQL set has the same change as V39.)
ALTER TABLE users ADD COLUMN IF NOT EXISTS tenant_id varchar(64) NULL;
CREATE INDEX IF NOT EXISTS idx_users_tenant ON users (tenant_id);
