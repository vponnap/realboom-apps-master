package com.rider.customerservice.rating.customerrating.application;

import java.time.Instant;

/** A stored customer rating as the use case returns it. */
public record CustomerRatingView(
        String id,
        String rideId,
        String customerId,
        String driverId,
        int rating,
        String comment,
        Instant createdAt
) {
}
