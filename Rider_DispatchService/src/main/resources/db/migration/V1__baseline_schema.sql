-- Copied verbatim from Rider_BookingsAPI/src/main/resources/db/migration/V1__baseline_schema.sql
-- (the "drivers", "driver_fcm_tokens" and "driver_ride_request_events" CREATE TABLE
-- statements only — the tables this service owns).

CREATE TABLE drivers (
    id                     VARCHAR(255) PRIMARY KEY,
    name                   VARCHAR(255),
    phone_number           VARCHAR(255) UNIQUE,
    email                  VARCHAR(255),
    firebase_uid           VARCHAR(255),
    auth_provider          VARCHAR(255),
    city                   VARCHAR(255),
    otp                    VARCHAR(255),
    onboarding_status      VARCHAR(255),
    profile_image_url      VARCHAR(255),
    vehicle_type           VARCHAR(255),
    vehicle_number         VARCHAR(255),
    vehicle_model          VARCHAR(255),
    license_number         VARCHAR(255),
    aadhaar_number         VARCHAR(255),
    pan_number             VARCHAR(255),
    account_holder_name    VARCHAR(255),
    account_number         VARCHAR(255),
    ifsc_code              VARCHAR(255),
    bank_name              VARCHAR(255),
    latitude               DOUBLE PRECISION,
    longitude              DOUBLE PRECISION,
    status                 VARCHAR(255) NOT NULL DEFAULT 'INACTIVE',
    is_driver_online       BOOLEAN NOT NULL DEFAULT FALSE,
    online_hours_count     DOUBLE PRECISION,
    last_active_at         TIMESTAMP,
    created_at             TIMESTAMP,
    updated_at             TIMESTAMP
);
CREATE INDEX idx_drivers_status_online_vehicle ON drivers(status, is_driver_online, vehicle_type);

CREATE TABLE driver_fcm_tokens (
    driver_id  VARCHAR(255) NOT NULL REFERENCES drivers(id),
    fcm_token  VARCHAR(255)
);
CREATE INDEX idx_driver_fcm_tokens_driver_id ON driver_fcm_tokens(driver_id);

CREATE TABLE driver_ride_request_events (
    id              VARCHAR(255) PRIMARY KEY,
    driver_id       VARCHAR(255),
    ride_id         VARCHAR(255),
    customer_id     VARCHAR(255),
    event_type      VARCHAR(255),
    reason          VARCHAR(255),
    pickup_location VARCHAR(255),
    drop_location   VARCHAR(255),
    distance_km     DOUBLE PRECISION,
    vehicle_type    VARCHAR(255),
    fare_amount     DOUBLE PRECISION,
    total_amount    DOUBLE PRECISION,
    created_at      TIMESTAMP
);
CREATE INDEX idx_driver_ride_request_events_driver_created ON driver_ride_request_events(driver_id, created_at);
CREATE INDEX idx_driver_ride_request_events_driver_ride_type ON driver_ride_request_events(driver_id, ride_id, event_type);
CREATE INDEX idx_driver_ride_request_events_driver_type ON driver_ride_request_events(driver_id, event_type);
