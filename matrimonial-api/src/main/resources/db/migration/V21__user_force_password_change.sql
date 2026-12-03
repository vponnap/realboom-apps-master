-- Flags an account (e.g. one auto-seeded by DefaultAdminSeeder) still on a default/assigned
-- password rather than one the user chose - see User.forcePasswordChange.

ALTER TABLE `users`
  ADD COLUMN `force_password_change` bit(1) NOT NULL DEFAULT b'0';
