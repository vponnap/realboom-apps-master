package com.rider.rideservice.shared.exception;

/**
 * The request conflicts with current ride state (for example a second active ride for the same
 * customer, or a driver already on another ride) — mapped to HTTP 409 by {@link GlobalExceptionHandler}.
 */
public class RideConflictException extends RuntimeException {
    public RideConflictException(String message) {
        super(message);
    }
}
