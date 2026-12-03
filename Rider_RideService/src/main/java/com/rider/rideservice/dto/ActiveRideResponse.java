package com.rider.rideservice.dto;

/**
 * Response body for {@code GET /rides/active?customerId=} — a minimal inter-service check
 * used by Rider_CustomerService's account-deletion safety guard (it must not hard-delete a
 * customer who still has a ride in flight). {@code rideId} is populated only when
 * {@code hasActiveRide} is true.
 */
public record ActiveRideResponse(boolean hasActiveRide, String rideId) {

    public static ActiveRideResponse none() {
        return new ActiveRideResponse(false, null);
    }

    public static ActiveRideResponse of(String rideId) {
        return new ActiveRideResponse(true, rideId);
    }
}
