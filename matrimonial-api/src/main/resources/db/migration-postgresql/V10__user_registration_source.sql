-- How each account came to exist (SELF sign-up, AGENT added, OPS added), so Ops can follow up self-registered customers
-- who are waiting for a plan. Rows written before this are read as SELF; the ones an agent added are marked from the
-- referral that names them. PostgreSQL counterpart of the MySQL migration V45__user_registration_source.
-- IF NOT EXISTS: harmless when the column was already added by hand.

ALTER TABLE users ADD COLUMN IF NOT EXISTS registration_source varchar(16) NOT NULL DEFAULT 'SELF';
CREATE INDEX IF NOT EXISTS idx_users_status_source ON users (account_status, registration_source, created_at);
UPDATE users SET registration_source = 'AGENT'
  WHERE id IN (SELECT referred_user_id FROM referrals WHERE agent_user_id IS NOT NULL AND referred_user_id IS NOT NULL);
