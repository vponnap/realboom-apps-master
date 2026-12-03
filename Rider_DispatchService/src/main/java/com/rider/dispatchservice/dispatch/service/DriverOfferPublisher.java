package com.rider.dispatchservice.dispatch.service;

import com.rider.dispatchservice.client.dto.RideDetails;

import java.time.Instant;

/**
 * Port for pushing live offer events to a driver's app. Implementations must be best-effort:
 * they never throw into the dispatch flow, because REST/FCM remain the authoritative paths.
 */
public interface DriverOfferPublisher {

    /** The driver has just been offered the ride, with no known offer window (older callers). */
    default void rideOffered(String rideId, RideDetails ride, String driverId) {
        rideOffered(rideId, ride, driverId, null, null);
    }

    /**
     * The driver has just been offered the ride.
     *
     * @param expiresAt  when the offer closes (the app counts down to it); null when unknown
     * @param ttlSeconds the offer's time-to-live in seconds; null when unknown
     */
    void rideOffered(String rideId, RideDetails ride, String driverId, Instant expiresAt, Integer ttlSeconds);

    /** The driver's offer timed out unanswered; the ride goes to the next driver. */
    void offerExpired(String rideId, String driverId);

    /** The driver's open offer is withdrawn because another driver accepted the ride. */
    void rideTaken(String rideId, String driverId);

    /** The driver's offer is withdrawn because the ride was cancelled; {@code reason} may be null. */
    void rideCancelled(String rideId, String driverId, String reason);
}
