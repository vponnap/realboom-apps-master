package com.rider.customerservice.shared.exception;

/** Domain/validation errors within this service (invalid input, bad state transition, etc). */
public class CustomerServiceException extends RuntimeException {
    public CustomerServiceException(String message) {
        super(message);
    }
}
