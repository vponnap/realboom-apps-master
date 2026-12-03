-- Corporate accounts + employee enrollment, ported verbatim from Rider_BookingsAPI's
-- src/main/resources/db/migration (the monolith this service is extracted from). Not part of
-- V1's baseline copy since the monolith's corporate/customer domains were never split apart
-- there — this is the first Customer-owned table added after the initial extraction.

CREATE TABLE corporate_accounts (
    id              VARCHAR(255) PRIMARY KEY,
    name            VARCHAR(255),
    gstin           VARCHAR(255) UNIQUE,
    billing_email   VARCHAR(255),
    contact_phone   VARCHAR(255),
    credit_limit    DOUBLE PRECISION,
    used_credit     DOUBLE PRECISION,
    active          BOOLEAN,
    created_at      TIMESTAMP,
    updated_at      TIMESTAMP
);

CREATE TABLE corporate_employees (
    id                   VARCHAR(255) PRIMARY KEY,
    customer_id          VARCHAR(255),
    corporate_account_id VARCHAR(255) REFERENCES corporate_accounts(id),
    cost_center          VARCHAR(255),
    employee_code        VARCHAR(255),
    active               BOOLEAN,
    enrolled_at          TIMESTAMP
);
CREATE INDEX idx_corporate_employees_customer_active ON corporate_employees(customer_id, active);
CREATE INDEX idx_corporate_employees_account_id ON corporate_employees(corporate_account_id);
