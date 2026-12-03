-- V6: the organization each customer-side record belongs to (the caller's session organization when it was created).
-- NULL for every existing row (stored before organizations): such a row stays visible to every caller until it is
-- backfilled with its organization, e.g.  UPDATE customers SET tenant_id = '<org id>' WHERE tenant_id IS NULL;
-- Uniqueness of phone_number / firebase_uid / gstin is intentionally unchanged (still platform-wide).
ALTER TABLE customers ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
ALTER TABLE customer_support_tickets ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
ALTER TABLE corporate_accounts ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
ALTER TABLE corporate_employees ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
ALTER TABLE user_feedbacks ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(255);
CREATE INDEX IF NOT EXISTS idx_customers_tenant ON customers(tenant_id);
CREATE INDEX IF NOT EXISTS idx_customer_support_tickets_tenant ON customer_support_tickets(tenant_id);
CREATE INDEX IF NOT EXISTS idx_corporate_accounts_tenant ON corporate_accounts(tenant_id);
CREATE INDEX IF NOT EXISTS idx_corporate_employees_tenant ON corporate_employees(tenant_id);
CREATE INDEX IF NOT EXISTS idx_user_feedbacks_tenant ON user_feedbacks(tenant_id);
