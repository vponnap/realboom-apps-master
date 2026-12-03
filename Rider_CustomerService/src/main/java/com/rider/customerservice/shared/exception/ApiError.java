package com.rider.customerservice.shared.exception;

import java.time.Instant;

/**
 * Plain error body returned by GlobalExceptionHandler. This service deliberately does NOT
 * use the monolith's {status, object, errorMsg} ResponseObject envelope — success responses
 * here are plain DTOs/records returned directly (mirroring Rider_RideService's
 * GET /rides/{rideId} and Rider_PaymentService's un-enveloped endpoints), so mixing an
 * enveloped error shape back in would reintroduce the same deserialization-mismatch class
 * of integration bug that motivated moving off the envelope in the first place.
 */
public record ApiError(String error, Instant timestamp) {
    public static ApiError of(String message) {
        return new ApiError(message, Instant.now());
    }
}
