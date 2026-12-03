package com.rider.rideservice.shared.exception;

/** No resource (typically a ride) exists with the given id — mapped to HTTP 404 by {@link GlobalExceptionHandler}. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
