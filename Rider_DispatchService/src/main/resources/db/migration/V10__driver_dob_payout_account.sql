-- V10: a driver's date of birth and payout bank account, both collected at registration.
-- The date of birth is optional (drivers registered before it was collected have none). Adding a nullable column
-- without a default is a metadata-only change in PostgreSQL.
ALTER TABLE drivers ADD COLUMN IF NOT EXISTS date_of_birth DATE NULL;

-- One payout account per driver, kept out of the drivers row so it never enters the Redis driver cache. tenant_id is
-- the driver's organization (null for drivers stored before organizations); every read filters on it.
-- The monolith's unused bank columns on drivers (account_holder_name, account_number, ifsc_code, bank_name) stay
-- unmapped and unused.
CREATE TABLE IF NOT EXISTS driver_payout_accounts (
    driver_id           VARCHAR(255) PRIMARY KEY,
    tenant_id           VARCHAR(255) NULL,
    account_holder_name VARCHAR(100) NOT NULL,
    account_number      VARCHAR(18)  NOT NULL,
    ifsc_code           VARCHAR(11)  NOT NULL,
    bank_name           VARCHAR(100) NULL,
    version             BIGINT       NOT NULL DEFAULT 0,
    created_at          TIMESTAMP,
    updated_at          TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_driver_payout_accounts_tenant ON driver_payout_accounts (tenant_id);
