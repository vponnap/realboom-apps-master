-- Baseline schema for Rider_CustomerService.
-- Tables copied verbatim from Rider_BookingsAPI's
-- src/main/resources/db/migration/V1__baseline_schema.sql (the monolith this service is
-- extracted from), limited to the 8 tables owned by the Customer + Rating + Support
-- domains this service now owns.
--
-- NOTE on `customers.wallet_balance`: kept in the schema for fidelity with the monolith's
-- table shape (so a future data migration/backfill lines up column-for-column), but this
-- service never reads or writes it. Wallet balance is Rider_PaymentService's derived
-- responsibility now, computed from its own `wallet_transactions` ledger — this column is
-- vestigial/unused here and must not become a second source of truth.

-- ── customers (Customer profile) ──────────────────────────────────────────────
CREATE TABLE customers (
    id                                          VARCHAR(255) PRIMARY KEY,
    name                                        VARCHAR(255),
    phone_number                                VARCHAR(255) UNIQUE,
    email                                       VARCHAR(255),
    firebase_uid                                VARCHAR(255) UNIQUE,
    auth_provider                               VARCHAR(255),
    profile_photo_url                           VARCHAR(255),
    profile_image_metadata_id                   VARCHAR(255),
    profile_image_file_name                     VARCHAR(255),
    profile_image_status                        VARCHAR(255),
    city                                        VARCHAR(255),
    otp                                         VARCHAR(255),
    onboarding_status                           VARCHAR(255),
    emergency_contact_name                      VARCHAR(255),
    emergency_contact_phone                     VARCHAR(255),
    emergency_contact_notify_on_ride_start      BOOLEAN,
    emergency_contact_notify_on_ride_end        BOOLEAN,
    status                                      VARCHAR(255),
    suspended_until                             TIMESTAMP,
    wallet_balance                              DOUBLE PRECISION, -- vestigial/unused: see note above
    preferred_payment_method                    VARCHAR(255),
    notifications_enabled                       BOOLEAN,
    login_alerts                                BOOLEAN,
    personalized_offers                         BOOLEAN,
    usage_analytics                             BOOLEAN,
    location_history                            BOOLEAN,
    saved_places_json                           TEXT,
    alternate_phone                             VARCHAR(255),
    gender                                      VARCHAR(255),
    date_of_birth                               VARCHAR(255),
    created_at                                  TIMESTAMP,
    updated_at                                  TIMESTAMP,
    version                                     BIGINT
);

CREATE TABLE customer_ride_preferences (
    customer_id VARCHAR(255) NOT NULL REFERENCES customers(id),
    preference  VARCHAR(255)
);
CREATE INDEX idx_customer_ride_preferences_customer_id ON customer_ride_preferences(customer_id);

CREATE TABLE customer_fcm_tokens (
    customer_id VARCHAR(255) NOT NULL REFERENCES customers(id),
    token       VARCHAR(255)
);
CREATE INDEX idx_customer_fcm_tokens_customer_id ON customer_fcm_tokens(customer_id);
CREATE INDEX idx_customer_fcm_tokens_token ON customer_fcm_tokens(token);

-- ── search_history ───────────────────────────────────────────────────────────
CREATE TABLE search_history (
    id          VARCHAR(255) PRIMARY KEY,
    user_id     VARCHAR(255),
    search_item VARCHAR(255),
    created_at  TIMESTAMP
);
CREATE INDEX idx_search_history_user_created ON search_history(user_id, created_at);

-- ── profile_image_metadata ───────────────────────────────────────────────────
CREATE TABLE profile_image_metadata (
    id                  VARCHAR(255) PRIMARY KEY,
    product_name        VARCHAR(255),
    file_name           VARCHAR(255),
    file_path           VARCHAR(255),
    file_status         VARCHAR(255),
    file_uploaded_date  VARCHAR(255),
    file_uploaded_time  VARCHAR(255)
);

-- ── trusted_contact_alerts ───────────────────────────────────────────────────
CREATE TABLE trusted_contact_alerts (
    id            VARCHAR(255) PRIMARY KEY,
    ride_id       VARCHAR(255),
    customer_id   VARCHAR(255),
    contact_name  VARCHAR(255),
    contact_phone VARCHAR(255),
    alert_type    VARCHAR(255),
    sent_at       TIMESTAMP
);
CREATE INDEX idx_trusted_contact_alerts_customer_id ON trusted_contact_alerts(customer_id);

-- ── user_feedbacks (DriverRatingFeedback / Rating domain) ────────────────────
CREATE TABLE user_feedbacks (
    id          VARCHAR(255) PRIMARY KEY,
    driver_id   VARCHAR(255),
    customer_id VARCHAR(255),
    ride_id     VARCHAR(255),
    rating      INTEGER,
    comment     TEXT,
    created_at  TIMESTAMP
);
CREATE INDEX idx_user_feedbacks_driver_created ON user_feedbacks(driver_id, created_at);
CREATE INDEX idx_user_feedbacks_customer_id ON user_feedbacks(customer_id);
CREATE INDEX idx_user_feedbacks_ride_id ON user_feedbacks(ride_id);

-- ── customer_support_tickets (Support domain) ────────────────────────────────
CREATE TABLE customer_support_tickets (
    id         VARCHAR(255) PRIMARY KEY,
    user_id    VARCHAR(255),
    subject    VARCHAR(255),
    message    TEXT,
    ride_id    VARCHAR(255),
    status     VARCHAR(255),
    created_at TIMESTAMP,
    updated_at TIMESTAMP
);
CREATE INDEX idx_customer_support_tickets_user_created ON customer_support_tickets(user_id, created_at);
