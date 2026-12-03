package com.rider.driverearningsservice.shared.exception;

/** Domain/validation errors within this service (invalid input, bad state transition, etc). */
public class DriverEarningsServiceException extends RuntimeException {
    public DriverEarningsServiceException(String message) {
        super(message);
    }
}
