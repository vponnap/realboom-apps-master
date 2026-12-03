-- How each account came to exist (SELF sign-up, AGENT added, OPS added), so Ops can follow up self-registered customers
-- who are waiting for a plan. Rows written before this are read as SELF; the ones an agent added are marked from the
-- referral that names them.
ALTER TABLE users ADD COLUMN registration_source VARCHAR(16) NOT NULL DEFAULT 'SELF';
CREATE INDEX idx_users_status_source ON users (account_status, registration_source, created_at);
UPDATE users SET registration_source = 'AGENT'
  WHERE id IN (SELECT referred_user_id FROM referrals WHERE agent_user_id IS NOT NULL AND referred_user_id IS NOT NULL);
