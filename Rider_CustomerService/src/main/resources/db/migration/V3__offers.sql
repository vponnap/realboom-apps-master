-- Promo codes / offers, ported verbatim from Rider_BookingsAPI's promo_codes +
-- promo_code_vehicle_types + promo_code_usages tables (the monolith this service is
-- extracted from) — see V2's header comment for why this wasn't part of V1's baseline copy.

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

CREATE TABLE promo_code_usages (
    id               VARCHAR(255) PRIMARY KEY,
    user_id          VARCHAR(255),
    promo_code       VARCHAR(255),
    ride_id          VARCHAR(255),
    discount_amount  DOUBLE PRECISION,
    used_at          TIMESTAMP
);
CREATE INDEX idx_promo_code_usages_user_code ON promo_code_usages(user_id, promo_code);
