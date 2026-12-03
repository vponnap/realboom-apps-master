-- V13: arrival/completion location checks, early drop with customer approval, and live trip share links
-- (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md section 7). Idempotent.

-- Where and how the trip was arrived at / ended. All nullable: older rides and rides without a usable position keep null.
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS arrival_distance_meters    INTEGER;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS completion_distance_meters INTEGER;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS actual_drop_lat            DOUBLE PRECISION;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS actual_drop_lng            DOUBLE PRECISION;
-- Set when the driver used a location override (no usable position); GPS_UNAVAILABLE, PICKUP_PIN_WRONG, DROP_PIN_WRONG, OTHER.
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS location_override_reason   VARCHAR(32);
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS early_drop_requested_at    TIMESTAMP WITH TIME ZONE;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS early_drop_expires_at      TIMESTAMP WITH TIME ZONE;

-- The timeout sweep only looks at rides waiting for the customer's early-drop answer.
CREATE INDEX IF NOT EXISTS idx_ride_requests_early_drop_due
    ON ride_requests (early_drop_expires_at) WHERE status = 'EARLY_DROP_REQUESTED';

-- EARLY_DROP_REQUESTED is still "in trip": the one-active-ride guards of V4 must include it. Each index is rebuilt inside
-- its own block: if existing data violates the new definition the block (DROP included) is rolled back, a warning is
-- raised and the previous index stays, so the migration never leaves the table without its guard.
DO $$
BEGIN
    BEGIN
        DROP INDEX IF EXISTS uq_ride_requests_active_customer;
        CREATE UNIQUE INDEX uq_ride_requests_active_customer
            ON ride_requests (customer_id)
            WHERE customer_id IS NOT NULL
              AND status IN ('CREATED', 'SEARCHING', 'DRIVER_ASSIGNED', 'DRIVER_ACCEPTED',
                             'DRIVER_ARRIVING', 'DRIVER_AT_PICKUP', 'RIDE_STARTED', 'EARLY_DROP_REQUESTED');
    EXCEPTION WHEN unique_violation THEN
        RAISE WARNING 'uq_ride_requests_active_customer NOT rebuilt with EARLY_DROP_REQUESTED: duplicates exist';
    END;
    BEGIN
        DROP INDEX IF EXISTS uq_ride_requests_active_driver;
        CREATE UNIQUE INDEX uq_ride_requests_active_driver
            ON ride_requests (driver_id)
            WHERE driver_id IS NOT NULL
              AND status IN ('DRIVER_ASSIGNED', 'DRIVER_ACCEPTED', 'DRIVER_ARRIVING',
                             'DRIVER_AT_PICKUP', 'RIDE_STARTED', 'EARLY_DROP_REQUESTED');
    EXCEPTION WHEN unique_violation THEN
        RAISE WARNING 'uq_ride_requests_active_driver NOT rebuilt with EARLY_DROP_REQUESTED: duplicates exist';
    END;
END
$$;

-- Live trip share links. Only the SHA-256 hash of the token is stored (the token itself travels after '#' in the link
-- and is never kept). One row per issued token; a ride may have several active ones (each "share" tap issues one, all
-- sharing the first one's expiry) and "stop sharing" revokes them all.
CREATE TABLE IF NOT EXISTS ride_share_links (
    id           VARCHAR(36)              NOT NULL PRIMARY KEY,
    tenant_id    VARCHAR(64),
    ride_id      VARCHAR(255)             NOT NULL,
    customer_id  VARCHAR(255)             NOT NULL,
    token_hash   VARCHAR(64)              NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at   TIMESTAMP WITH TIME ZONE,
    -- When the ride stopped being trackable (completed, cancelled ...); expires_at is then capped at ended_at + grace.
    ended_at     TIMESTAMP WITH TIME ZONE,
    version      BIGINT                   NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_ride_share_links_token_hash ON ride_share_links (token_hash);
CREATE INDEX IF NOT EXISTS idx_ride_share_links_tenant_ride ON ride_share_links (tenant_id, ride_id);
CREATE INDEX IF NOT EXISTS idx_ride_share_links_ride_active ON ride_share_links (ride_id) WHERE revoked_at IS NULL;
