-- Ride microservice baseline schema.
--
-- Adapted from Rider_BookingsAPI/src/main/resources/db/migration/V1__baseline_schema.sql
-- (ride_requests + its 3 child collection tables, ride_lifecycle_entries, trip_history,
-- sos_alerts). The child/audit tables (ride_declined_driver_ids, ride_current_offered_driver_ids,
-- ride_preferences, ride_lifecycle_entries, sos_alerts) keep the monolith's column layout as-is.
-- ride_requests and trip_history are re-keyed to the HLD §4.2 state machine and the mandated
-- inter-service REST contract (customerId/estimatedFare/finalFare instead of the monolith's
-- userId/fareAmount/totalAmount naming) — new columns (final_fare, payment_id,
-- cancellation_reason, cancelled_by, cancellation_fee) support states/fields that did not
-- exist in the monolith's PENDING/EN_ROUTE/ARRIVED status model.

-- ── ride_requests ────────────────────────────────────────────────────────────
CREATE TABLE ride_requests (
    id                          VARCHAR(255) PRIMARY KEY,
    version                     BIGINT,
    customer_id                 VARCHAR(255),
    driver_id                   VARCHAR(255),
    pickup_address              VARCHAR(255),
    drop_address                VARCHAR(255),
    pickup_lat                  DOUBLE PRECISION,
    pickup_lng                  DOUBLE PRECISION,
    drop_lat                    DOUBLE PRECISION,
    drop_lng                    DOUBLE PRECISION,
    distance_km                 DOUBLE PRECISION,
    vehicle_type                VARCHAR(255),
    estimated_fare              DOUBLE PRECISION,
    final_fare                  DOUBLE PRECISION,
    promo_code                  VARCHAR(255),
    discount_amount             DOUBLE PRECISION,
    otp                         VARCHAR(255),
    otp_verified                BOOLEAN NOT NULL DEFAULT FALSE,
    status                      VARCHAR(255) NOT NULL DEFAULT 'CREATED',
    payment_method              VARCHAR(255) NOT NULL DEFAULT 'Cash',
    payment_status              VARCHAR(255) NOT NULL DEFAULT 'PENDING',
    payment_id                  VARCHAR(255),
    current_offer_expires_at    TIMESTAMP,
    created_at                  TIMESTAMP,
    scheduled_at                TIMESTAMP,
    notes                       VARCHAR(255),
    pnr_number                  VARCHAR(255),
    train_number                VARCHAR(255),
    arrival_station             VARCHAR(255),
    cancellation_reason         VARCHAR(500),
    cancelled_by                VARCHAR(50),
    cancellation_fee            DOUBLE PRECISION
);
CREATE INDEX idx_ride_requests_status_created ON ride_requests(status, created_at);
CREATE INDEX idx_ride_requests_customer_created ON ride_requests(customer_id, created_at);
CREATE INDEX idx_ride_requests_driver_created ON ride_requests(driver_id, created_at);
CREATE INDEX idx_ride_requests_driver_status ON ride_requests(driver_id, status);
CREATE INDEX idx_ride_requests_customer_status ON ride_requests(customer_id, status);

CREATE TABLE ride_declined_driver_ids (
    ride_id   VARCHAR(255) NOT NULL REFERENCES ride_requests(id),
    driver_id VARCHAR(255)
);
CREATE INDEX idx_ride_declined_driver_ids_ride_id ON ride_declined_driver_ids(ride_id);

CREATE TABLE ride_current_offered_driver_ids (
    ride_id   VARCHAR(255) NOT NULL REFERENCES ride_requests(id),
    driver_id VARCHAR(255)
);
CREATE INDEX idx_ride_current_offered_driver_ids_ride_id ON ride_current_offered_driver_ids(ride_id);
CREATE INDEX idx_ride_current_offered_driver_ids_driver_id ON ride_current_offered_driver_ids(driver_id);

CREATE TABLE ride_preferences (
    ride_id    VARCHAR(255) NOT NULL REFERENCES ride_requests(id),
    preference VARCHAR(255)
);
CREATE INDEX idx_ride_preferences_ride_id ON ride_preferences(ride_id);

-- Child table for the ride's append-only audit trail — real FK, appended via direct insert
-- (RideLifecycleLogger), never via the parent's save().
CREATE TABLE ride_lifecycle_entries (
    id                            VARCHAR(255) PRIMARY KEY,
    ride_id                       VARCHAR(255) NOT NULL REFERENCES ride_requests(id),
    event_name                    VARCHAR(255),
    from_status                   VARCHAR(255),
    to_status                     VARCHAR(255),
    actor_id                      VARCHAR(255),
    actor_role                    VARCHAR(255),
    metadata_json                 TEXT,
    occurred_at                   TIMESTAMP,
    duration_from_prev_event_ms   BIGINT,
    expected_sla_ms               BIGINT,
    sla_breached                  BOOLEAN
);
CREATE INDEX idx_ride_lifecycle_entries_ride_id ON ride_lifecycle_entries(ride_id);

-- ── trip_history ─────────────────────────────────────────────────────────────
CREATE TABLE trip_history (
    id              VARCHAR(255) PRIMARY KEY,
    driver_id       VARCHAR(255),
    customer_id     VARCHAR(255),
    ride_id         VARCHAR(255),
    pickup_address  VARCHAR(255),
    drop_address    VARCHAR(255),
    pickup_lat      DOUBLE PRECISION,
    pickup_lng      DOUBLE PRECISION,
    drop_lat        DOUBLE PRECISION,
    drop_lng        DOUBLE PRECISION,
    distance_km     DOUBLE PRECISION,
    vehicle_type    VARCHAR(255),
    final_fare      DOUBLE PRECISION,
    status          VARCHAR(255),
    timestamp       TIMESTAMP,
    completed_at    TIMESTAMP
);
CREATE INDEX idx_trip_history_driver_timestamp ON trip_history(driver_id, timestamp);
CREATE INDEX idx_trip_history_customer_timestamp ON trip_history(customer_id, timestamp);
CREATE INDEX idx_trip_history_ride_id ON trip_history(ride_id);
CREATE INDEX idx_trip_history_driver_status ON trip_history(driver_id, status);

-- ── sos_alerts ───────────────────────────────────────────────────────────────
CREATE TABLE sos_alerts (
    id           VARCHAR(255) PRIMARY KEY,
    ride_id      VARCHAR(255),
    user_id      VARCHAR(255),
    user_type    VARCHAR(255),
    lat          DOUBLE PRECISION,
    lng          DOUBLE PRECISION,
    message      VARCHAR(255),
    status       VARCHAR(255) NOT NULL DEFAULT 'NEW',
    created_at   TIMESTAMP,
    escalated_at TIMESTAMP
);
CREATE INDEX idx_sos_alerts_status_created ON sos_alerts(status, created_at);
CREATE INDEX idx_sos_alerts_ride_created ON sos_alerts(ride_id, created_at);

-- ── shedlock ─────────────────────────────────────────────────────────────────
-- Required by shedlock-provider-jdbc-template (SosEscalationScheduler / ScheduledRideService).
CREATE TABLE shedlock (
    name       VARCHAR(64) NOT NULL PRIMARY KEY,
    lock_until TIMESTAMP(3) NOT NULL,
    locked_at  TIMESTAMP(3) NOT NULL,
    locked_by  VARCHAR(255) NOT NULL
);
