package com.rider.customerservice.rating.customerrating.adapter.in;

import com.rider.customerservice.rating.customerrating.application.CustomerRatingView;

/** Bare JSON answer (no envelope, like {@code RatingResponse}); {@code createdAt} is ISO-8601 UTC. */
public record CustomerRatingResponse(
        String id,
        String rideId,
        String customerId,
        String driverId,
        Integer rating,
        String comment,
        String createdAt
) {

    static CustomerRatingResponse from(CustomerRatingView view) {
        return new CustomerRatingResponse(view.id(), view.rideId(), view.customerId(), view.driverId(), view.rating(),
                view.comment(), view.createdAt() == null ? null : view.createdAt().toString());
    }
}
