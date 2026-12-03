-- V6: a driver's phone number is unique per organization instead of platform-wide.
-- Two partial unique indexes: among unowned rows (tenant_id IS NULL: drivers stored before organizations) and per
-- organization (tenant_id IS NOT NULL). NULL phone numbers stay unrestricted, as under the old constraint.
ALTER TABLE drivers DROP CONSTRAINT IF EXISTS drivers_phone_number_key;
CREATE UNIQUE INDEX IF NOT EXISTS ux_drivers_phone_unowned ON drivers (phone_number)
    WHERE tenant_id IS NULL AND phone_number IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_drivers_tenant_phone ON drivers (tenant_id, phone_number)
    WHERE tenant_id IS NOT NULL AND phone_number IS NOT NULL;
