-- V16: driver-nearby alert, waiting charge, early-drop confirmation call and the ops dispute queue
-- (docs/RIDE_FLOW_FIXES_2026-11.md sections 3-5). Idempotent; every new column is nullable so older rides stay valid.

-- Waiting at pickup: when the driver arrived, the free minutes and the per-minute rate snapshotted at arrival, and what
-- the start of the trip charged (already included in estimated_fare, like long_pickup_fee).
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS arrived_at_pickup_at               TIMESTAMP WITH TIME ZONE;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS free_waiting_minutes               INTEGER;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS waiting_charge_per_min             NUMERIC(12, 4);
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS waiting_minutes                    INTEGER;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS waiting_charge                     NUMERIC(12, 2);

-- Once-per-ride notification markers, claimed with a conditional update (null -> now) so concurrent pings, instances or
-- scheduler runs send each notification once.
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS driver_nearby_notified_at          TIMESTAMP WITH TIME ZONE;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS waiting_charge_started_notified_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS early_drop_voice_call_at           TIMESTAMP WITH TIME ZONE;

-- Dispute of a ride completed without the customer's approval. Status: OPEN, RESOLVED_ACCEPTED, RESOLVED_ADJUSTED,
-- RESOLVED_REFUNDED (null = no dispute). Reason: EARLY_DROP_TIMEOUT, EARLY_DROP_DISPUTED_BY_CALL, COMPLETED_WITH_OVERRIDE.
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS dispute_status                     VARCHAR(32);
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS dispute_reason                     VARCHAR(64);
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS dispute_opened_at                  TIMESTAMP WITH TIME ZONE;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS dispute_resolved_at                TIMESTAMP WITH TIME ZONE;
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS dispute_resolved_by                VARCHAR(64);
ALTER TABLE ride_requests ADD COLUMN IF NOT EXISTS dispute_note                       VARCHAR(500);

ALTER TABLE ride_requests DROP CONSTRAINT IF EXISTS ck_ride_requests_dispute_status;
ALTER TABLE ride_requests ADD CONSTRAINT ck_ride_requests_dispute_status CHECK (
    dispute_status IS NULL
    OR dispute_status IN ('OPEN', 'RESOLVED_ACCEPTED', 'RESOLVED_ADJUSTED', 'RESOLVED_REFUNDED'));

-- The ops dispute queue: one organization's disputes by status, newest first.
CREATE INDEX IF NOT EXISTS idx_ride_requests_tenant_dispute
    ON ride_requests (tenant_id, dispute_status, dispute_opened_at);

-- The waiting-charge sweep only looks at rides waiting at pickup that were not told yet.
CREATE INDEX IF NOT EXISTS idx_ride_requests_waiting_due
    ON ride_requests (arrived_at_pickup_at)
    WHERE status = 'DRIVER_AT_PICKUP' AND waiting_charge_started_notified_at IS NULL;

-- The confirmation-call sweep only looks at early drops still waiting for an answer that were not called yet.
CREATE INDEX IF NOT EXISTS idx_ride_requests_early_drop_call_due
    ON ride_requests (early_drop_requested_at)
    WHERE status = 'EARLY_DROP_REQUESTED' AND early_drop_voice_call_at IS NULL;

-- Inbox of consumed integration events (nms-voice-responses): an event id is acted on once, so a Kafka replay or a
-- redelivery after a crash changes nothing.
CREATE TABLE IF NOT EXISTS ride_inbox_events (
    event_id    VARCHAR(128)             NOT NULL PRIMARY KEY,
    topic       VARCHAR(128)             NOT NULL,
    ride_id     VARCHAR(255),
    received_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_ride_inbox_events_received ON ride_inbox_events (received_at);
