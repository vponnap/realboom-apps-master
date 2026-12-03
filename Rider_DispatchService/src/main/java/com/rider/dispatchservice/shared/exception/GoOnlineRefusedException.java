package com.rider.dispatchservice.shared.exception;

import org.springframework.http.HttpStatus;

/**
 * A driver may not go online now: no active subscription (409) or the subscription could not be checked (503). Carries a code the
 * Driver app reads ({@code errorCode} of the response envelope).
 */
public class GoOnlineRefusedException extends RuntimeException {

    private final String errorCode;
    private final HttpStatus status;

    public GoOnlineRefusedException(String errorCode, String message, HttpStatus status) {
        super(message);
        this.errorCode = errorCode;
        this.status = status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
