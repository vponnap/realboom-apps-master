package com.rider.customerservice.rating.dto;

/** Ported field shape from Rider_BookingsAPI's feedback/dto/DriverRatingFeedbackResponse.java. */
public record RatingResponse(
        String id,
        String rideId,
        String customerId,
        String driverId,
        Integer rating,
        String comment,
        String createdAt
) {
}
