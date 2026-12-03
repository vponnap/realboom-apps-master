package com.rider.customerservice.client.dto;

/**
 * Mirrors Rider_RideService's {@code com.rider.rideservice.dto.ActiveRideResponse} — the body
 * returned (wrapped in {@link RideServiceApiResponse}) by {@code GET /rides/active?customerId=}.
 * {@code rideId} is only populated when {@code hasActiveRide} is true.
 */
public record RideActiveResponse(boolean hasActiveRide, String rideId) {
}
