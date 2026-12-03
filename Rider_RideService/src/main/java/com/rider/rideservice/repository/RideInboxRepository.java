package com.rider.rideservice.repository;

import java.time.Instant;

/** Persistence port of the integration-event inbox ({@code ride_inbox_events}). */
public interface RideInboxRepository {

    /** True when the event was already consumed. */
    boolean contains(String eventId);

    /**
     * Records the event as consumed.
     *
     * @return true when this call recorded it, false when it was already there (a concurrent or repeated delivery)
     */
    boolean record(String eventId, String topic, String rideId, Instant receivedAt);
}
