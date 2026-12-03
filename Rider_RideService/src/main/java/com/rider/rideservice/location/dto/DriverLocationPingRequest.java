package com.rider.rideservice.location.dto;

import jakarta.validation.constraints.NotNull;

/**
 * Inbound body for {@code POST /rides/{rideId}/location} — the driver app's periodic ping.
 * {@code rideId} comes from the path and {@code timestamp} is stamped server-side (same
 * "client only sends what it can't derive itself" convention as
 * {@code SendChatMessageRequest} deriving sender identity from the JWT rather than the body).
 */
public record DriverLocationPingRequest(
        @NotNull Double lat,
        @NotNull Double lng,
        Double headingDegrees,
        Double speedKmh
) {
}
