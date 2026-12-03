-- V17: when the current driver search started, so the no-driver timeout (ride.search.noDriverTimeoutSeconds) counts from
-- the start of the search and not from the booking (a scheduled ride starts searching long after it was booked).
-- Zone-less like created_at (written on the service clock). Nullable: rides from before this column fall back to
-- created_at. Idempotent.
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS search_started_at TIMESTAMP;

-- The no-driver sweep reads only SEARCHING rides, oldest search first.
CREATE INDEX IF NOT EXISTS idx_ride_requests_searching_started
    ON ride_requests ((COALESCE(search_started_at, created_at)))
    WHERE status = 'SEARCHING';
