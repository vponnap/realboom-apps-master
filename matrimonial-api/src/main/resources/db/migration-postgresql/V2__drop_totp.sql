-- Two-factor authentication now lives entirely in Rider_UAM. The matrimony API no longer stores TOTP secrets or the
-- "TOTP mandatory" policy flag. totp_enabled was NOT NULL with no default, so it has to go before the entity stops
-- writing it. Stored secrets are discarded; users enrol again in UAM. (Mirrors MySQL V37__drop_totp.sql.)
ALTER TABLE users DROP COLUMN IF EXISTS totp_enabled, DROP COLUMN IF EXISTS totp_secret;
ALTER TABLE security_policy DROP COLUMN IF EXISTS totp_mandatory;
