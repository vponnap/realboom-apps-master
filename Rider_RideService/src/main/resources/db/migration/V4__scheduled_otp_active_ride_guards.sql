-- V4: scheduled-ride dispatch/reminder support, start-OTP attempt limiting, and
-- one-active-ride-per-customer / one-active-ride-per-driver guards. Idempotent.

ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS otp_failed_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS otp_locked_until TIMESTAMP;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS scheduled_reminder_sent_at TIMESTAMP;

-- The scheduler scans only SCHEDULED rows by scheduled_at.
CREATE INDEX IF NOT EXISTS idx_ride_requests_scheduled_due
    ON ride_requests (scheduled_at) WHERE status = 'SCHEDULED';

-- "Active" = in dispatch or in trip. SCHEDULED (future) and post-trip payment states are
-- deliberately excluded so a future booking or a slow payment never blocks a new ride.
-- Each index is created only if existing data allows it: if duplicates already exist the
-- CREATE fails with unique_violation, a warning is raised and the migration still succeeds
-- (the application-level check in RideService keeps enforcing the rule). Clean the duplicates up
-- and re-run the CREATE UNIQUE INDEX statement manually to get the database-level guarantee.
DO $$
BEGIN
    BEGIN
        CREATE UNIQUE INDEX IF NOT EXISTS uq_ride_requests_active_customer
            ON ride_requests (customer_id)
            WHERE customer_id IS NOT NULL
              AND status IN ('CREATED', 'SEARCHING', 'DRIVER_ASSIGNED', 'DRIVER_ACCEPTED',
                             'DRIVER_ARRIVING', 'DRIVER_AT_PICKUP', 'RIDE_STARTED');
    EXCEPTION WHEN unique_violation THEN
        RAISE WARNING 'uq_ride_requests_active_customer NOT created: customers with more than one active ride exist';
    END;
    BEGIN
        CREATE UNIQUE INDEX IF NOT EXISTS uq_ride_requests_active_driver
            ON ride_requests (driver_id)
            WHERE driver_id IS NOT NULL
              AND status IN ('DRIVER_ASSIGNED', 'DRIVER_ACCEPTED', 'DRIVER_ARRIVING',
                             'DRIVER_AT_PICKUP', 'RIDE_STARTED');
    EXCEPTION WHEN unique_violation THEN
        RAISE WARNING 'uq_ride_requests_active_driver NOT created: drivers with more than one active ride exist';
    END;
END
$$;
