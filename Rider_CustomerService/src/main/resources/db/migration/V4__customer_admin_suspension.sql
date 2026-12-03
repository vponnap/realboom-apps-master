-- Admin suspension audit fields for POST /api/v1/internal/admin/customers/{id}/suspend
-- (InternalAdminCustomerController). Both are nullable and cleared again on reactivation.
-- Plus a created_at index backing the admin list sort (created_at DESC) and the
-- monthly-signup stats (range counts on created_at).
ALTER TABLE customers ADD COLUMN suspension_reason VARCHAR(1000);
ALTER TABLE customers ADD COLUMN suspended_by      VARCHAR(255);

CREATE INDEX idx_customers_created_at ON customers(created_at);
