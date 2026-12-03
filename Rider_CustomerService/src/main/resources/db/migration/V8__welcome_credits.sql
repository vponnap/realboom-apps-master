-- When a customer's welcome credits were granted. NULL means still to grant, and the job picks those rows up.
-- Everyone already here counts as done: only customers who join from now on receive the credits.
ALTER TABLE customers ADD COLUMN IF NOT EXISTS welcome_credits_granted_at TIMESTAMP;
UPDATE customers SET welcome_credits_granted_at = CURRENT_TIMESTAMP WHERE welcome_credits_granted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_customers_welcome_credits_pending ON customers (created_at)
    WHERE welcome_credits_granted_at IS NULL;
