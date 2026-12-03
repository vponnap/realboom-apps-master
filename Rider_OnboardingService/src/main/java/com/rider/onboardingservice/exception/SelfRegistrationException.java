package com.rider.onboardingservice.exception;

import org.springframework.http.HttpStatus;

/** A sign-up refused for a reason the form can act on: carries the HTTP status and a machine-readable code. */
public class SelfRegistrationException extends RuntimeException {
    private final HttpStatus status;
    private final String errorCode;

    public SelfRegistrationException(HttpStatus status, String errorCode, String message) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
