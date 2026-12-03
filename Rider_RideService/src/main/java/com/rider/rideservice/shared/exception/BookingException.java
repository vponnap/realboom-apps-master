package com.rider.rideservice.shared.exception;

/** Domain/validation failure in the ride booking flow — mapped to HTTP 400 by {@link GlobalExceptionHandler}. */
public class BookingException extends RuntimeException {
    public BookingException(String message) {
        super(message);
    }
}
