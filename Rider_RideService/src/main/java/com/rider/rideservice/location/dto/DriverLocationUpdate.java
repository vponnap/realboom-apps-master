package com.rider.rideservice.location.dto;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;

/**
 * Payload for the ride-scoped live-location relay: the driver app's periodic ping while a ride
 * is active, published on {@code /topic/rides/{rideId}/location} for the one rider watching this
 * specific ride (see DriverLocationRelayService javadoc for how this differs from — and does
 * NOT touch — Location service's own Redis-backed GPS store).
 *
 * {@code rideId} is echoed back in the payload (in addition to being in the destination path)
 * so a client subscribed to multiple ride topics at once doesn't need to parse the topic string
 * to know which ride an inbound frame belongs to — same shape convention as
 * {@code CallEventMessage}/{@code ChatMessageDto}.
 */
public record DriverLocationUpdate(
        String rideId,
        @NotNull Double lat,
        @NotNull Double lng,
        Double headingDegrees,
        Double speedKmh,
        LocalDateTime timestamp
) {
}
