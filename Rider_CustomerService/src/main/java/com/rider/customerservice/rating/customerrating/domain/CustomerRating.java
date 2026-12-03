package com.rider.customerservice.rating.customerrating.domain;

import java.time.Instant;

/**
 * A driver's rating of the customer they drove on one ride (one rating per ride).
 *
 * @param tenantId organization of the driver's session when the rating was given, null for a caller without one
 */
public record CustomerRating(
        String id,
        String tenantId,
        String rideId,
        String customerId,
        String driverId,
        int rating,
        String comment,
        Instant createdAt
) {
}
