-- Baseline schema for the Pricing microservice (PostgreSQL).
-- Table/column definitions copied verbatim from the monolith's
-- Rider_BookingsAPI/src/main/resources/db/migration/V1__baseline_schema.sql for the
-- fare/promo tables this service owns. Mirrors the JPA entity mappings 1:1 — see each
-- *Entity.java for the authoritative field list.

-- ── fare_configs ─────────────────────────────────────────────────────────────
CREATE TABLE fare_configs (
    id                            VARCHAR(255) PRIMARY KEY,
    active                        BOOLEAN NOT NULL DEFAULT FALSE,
    effective_from                TIMESTAMP,
    max_surge_multiplier          DOUBLE PRECISION NOT NULL DEFAULT 0,
    trigger_driver_count_below    INTEGER NOT NULL DEFAULT 0,
    trigger_ride_requests_above   INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE fare_config_vehicle_rates (
    fare_config_id          VARCHAR(255) NOT NULL REFERENCES fare_configs(id),
    vehicle_type            VARCHAR(255) NOT NULL,
    base_fare               DOUBLE PRECISION NOT NULL DEFAULT 0,
    per_km_rate             DOUBLE PRECISION NOT NULL DEFAULT 0,
    per_minute_rate         DOUBLE PRECISION NOT NULL DEFAULT 0,
    minimum_fare            DOUBLE PRECISION NOT NULL DEFAULT 0,
    night_charge_pct        DOUBLE PRECISION NOT NULL DEFAULT 0,
    waiting_charge_per_min  DOUBLE PRECISION NOT NULL DEFAULT 0,
    PRIMARY KEY (fare_config_id, vehicle_type)
);

-- ── promo_codes ──────────────────────────────────────────────────────────────
CREATE TABLE promo_codes (
    id                  VARCHAR(255) PRIMARY KEY,
    code                VARCHAR(255) UNIQUE,
    description         VARCHAR(255),
    discount_type       VARCHAR(255),
    discount_value      DOUBLE PRECISION,
    max_discount_amount DOUBLE PRECISION,
    min_order_amount    DOUBLE PRECISION NOT NULL DEFAULT 0,
    usage_limit         INTEGER NOT NULL DEFAULT 0,
    used_count          INTEGER NOT NULL DEFAULT 0,
    per_user_limit      INTEGER NOT NULL DEFAULT 1,
    valid_from          TIMESTAMP,
    valid_until         TIMESTAMP,
    is_active           BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE promo_code_vehicle_types (
    promo_code_id VARCHAR(255) NOT NULL REFERENCES promo_codes(id),
    vehicle_type  VARCHAR(255)
);
CREATE INDEX idx_promo_vehicle_types_promo_id ON promo_code_vehicle_types(promo_code_id);

-- ── promo_code_usages ────────────────────────────────────────────────────────
CREATE TABLE promo_code_usages (
    id               VARCHAR(255) PRIMARY KEY,
    user_id          VARCHAR(255),
    promo_code       VARCHAR(255),
    ride_id          VARCHAR(255),
    discount_amount  DOUBLE PRECISION,
    used_at          TIMESTAMP
);
CREATE INDEX idx_promo_code_usages_user_code ON promo_code_usages(user_id, promo_code);
