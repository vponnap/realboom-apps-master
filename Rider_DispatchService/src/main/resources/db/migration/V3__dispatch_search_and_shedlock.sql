-- Multi-round dispatch state and atomic ride claim (CAB-03/04/15).
CREATE TABLE IF NOT EXISTS dispatch_search (
    ride_id             VARCHAR(255) PRIMARY KEY,
    status              VARCHAR(32)  NOT NULL,
    round_no            INTEGER      NOT NULL DEFAULT 0,
    radius_index        INTEGER      NOT NULL DEFAULT 0,
    requested_radius_km DOUBLE PRECISION,
    pickup_lat          DOUBLE PRECISION,
    pickup_lng          DOUBLE PRECISION,
    vehicle_type        VARCHAR(255),
    assigned_driver_id  VARCHAR(255),
    next_round_at       TIMESTAMP,
    started_at          TIMESTAMP    NOT NULL,
    updated_at          TIMESTAMP    NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_dispatch_search_status ON dispatch_search(status);
CREATE INDEX IF NOT EXISTS idx_driver_ride_request_events_ride_driver ON driver_ride_request_events(ride_id, driver_id);

-- Lease lock table for shedlock-provider-jdbc-template (CAB-14).
CREATE TABLE IF NOT EXISTS shedlock (
    name       VARCHAR(64)  NOT NULL PRIMARY KEY,
    lock_until TIMESTAMP(3) NOT NULL,
    locked_at  TIMESTAMP(3) NOT NULL,
    locked_by  VARCHAR(255) NOT NULL
);
