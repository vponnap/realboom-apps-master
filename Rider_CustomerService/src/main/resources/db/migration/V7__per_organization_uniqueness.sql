-- V7: phone numbers, GSTINs and promo codes are unique per organization instead of platform-wide.
-- Each value gets two partial unique indexes: one among unowned rows (tenant_id IS NULL: rows stored before
-- organizations, and shared promos) and one per organization (tenant_id IS NOT NULL). NULL phone numbers / GSTINs stay
-- unrestricted, as under the old constraints. firebase_uid stays unique platform-wide (one login account).
ALTER TABLE customers DROP CONSTRAINT IF EXISTS customers_phone_number_key;
CREATE UNIQUE INDEX IF NOT EXISTS ux_customers_phone_unowned ON customers (phone_number)
    WHERE tenant_id IS NULL AND phone_number IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_customers_tenant_phone ON customers (tenant_id, phone_number)
    WHERE tenant_id IS NOT NULL AND phone_number IS NOT NULL;

ALTER TABLE corporate_accounts DROP CONSTRAINT IF EXISTS corporate_accounts_gstin_key;
CREATE UNIQUE INDEX IF NOT EXISTS ux_corporate_accounts_gstin_unowned ON corporate_accounts (gstin)
    WHERE tenant_id IS NULL AND gstin IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_corporate_accounts_tenant_gstin ON corporate_accounts (tenant_id, gstin)
    WHERE tenant_id IS NOT NULL AND gstin IS NOT NULL;

-- Promo codes: nullable tenant_id (NULL = shared by every organization; a value = that organization's own promo, which
-- wins over a shared promo of the same code for it). Redemptions are per organization (NULL on existing rows; backfill
-- e.g.  UPDATE promo_code_usages SET tenant_id = '<org id>' WHERE tenant_id IS NULL;).
ALTER TABLE promo_codes ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
ALTER TABLE promo_code_usages ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
ALTER TABLE promo_codes DROP CONSTRAINT IF EXISTS promo_codes_code_key;
CREATE UNIQUE INDEX IF NOT EXISTS ux_promo_codes_code_shared ON promo_codes (code)
    WHERE tenant_id IS NULL AND code IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_promo_codes_tenant_code ON promo_codes (tenant_id, code)
    WHERE tenant_id IS NOT NULL AND code IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_promo_code_usages_tenant ON promo_code_usages (tenant_id, user_id, promo_code);
