package com.rider.driverearningsservice.shared.exception;

/** The request conflicts with the current state (for example a payout that was already processed): 409. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
