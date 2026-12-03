-- Two more ops-configurable security-policy toggles: force a password change on a
-- user's first-ever login, and make TOTP mandatory for everyone (not just OPS).
-- Defaulted to false so existing installs keep today's behavior until an ops user
-- turns them on.

ALTER TABLE `security_policy`
  ADD COLUMN `force_password_change_on_first_login` boolean NOT NULL DEFAULT false,
  ADD COLUMN `totp_mandatory` boolean NOT NULL DEFAULT false;
