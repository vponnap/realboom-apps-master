package com.rider.customerservice.shared.exception;

/**
 * The request is valid and the caller allowed, but the current state forbids it (for example a ride that is not
 * finished yet, or a rating already given). GlobalExceptionHandler maps it to HTTP 409 with the message.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
