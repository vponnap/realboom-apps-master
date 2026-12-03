package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidGoogleAccountException extends ApiException {
    public InvalidGoogleAccountException(String message) {
        super(HttpStatus.UNAUTHORIZED, "INVALID_GOOGLE_ACCOUNT", message);
    }
}
