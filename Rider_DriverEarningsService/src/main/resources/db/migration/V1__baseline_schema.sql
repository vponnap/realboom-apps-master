-- Baseline schema for Rider_DriverEarningsService. Tables ported from Rider_BookingsAPI's
-- driver_payouts/driver_incentives (the monolith this service absorbs those two features
-- from) — see each entity's own javadoc for field-level provenance. Earnings/trips/payments/
-- performance are computed live from Rider_RideService/Rider_CustomerService/
-- Rider_DispatchService, not persisted here — this service owns no ride or rating ledger.

CREATE TABLE driver_payouts (
    id                   VARCHAR(255) PRIMARY KEY,
    driver_id            VARCHAR(255) NOT NULL,
    requested_amount     DOUBLE PRECISION NOT NULL,
    status               VARCHAR(255) NOT NULL DEFAULT 'PENDING',
    account_holder_name  VARCHAR(255),
    account_number       VARCHAR(255),
    ifsc_code            VARCHAR(255),
    bank_name            VARCHAR(255),
    utr_number           VARCHAR(255),
    admin_notes          VARCHAR(1000),
    requested_at         TIMESTAMP,
    processed_at         TIMESTAMP
);
CREATE INDEX idx_driver_payouts_driver_status ON driver_payouts(driver_id, status);

CREATE TABLE driver_incentives (
    id               VARCHAR(255) PRIMARY KEY,
    driver_id        VARCHAR(255) NOT NULL,
    rule_name        VARCHAR(255) NOT NULL,
    description      VARCHAR(255),
    bonus_amount     DOUBLE PRECISION NOT NULL DEFAULT 0,
    week_start_date  DATE,
    awarded_at       TIMESTAMP,
    status           VARCHAR(255) NOT NULL DEFAULT 'PENDING'
);
CREATE INDEX idx_driver_incentives_driver_week ON driver_incentives(driver_id, week_start_date);
