package com.rider.driverearningsservice.shared.exception;

import java.time.Instant;

/**
 * Plain error body returned by GlobalExceptionHandler — no {status, object, errorMsg}
 * envelope, same no-envelope convention as Rider_RideService/Rider_CustomerService/
 * Rider_PaymentService.
 */
public record ApiError(String error, Instant timestamp) {
    public static ApiError of(String message) {
        return new ApiError(message, Instant.now());
    }
}
