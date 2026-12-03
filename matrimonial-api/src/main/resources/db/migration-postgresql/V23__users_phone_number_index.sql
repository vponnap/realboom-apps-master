-- Duplicate-mobile check when an agent adds a customer looks accounts up by phone number.
CREATE INDEX IF NOT EXISTS ix_users_phone_number ON users (phone_number);
