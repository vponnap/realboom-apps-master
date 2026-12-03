package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidOrExpiredTokenException extends ApiException {
    public InvalidOrExpiredTokenException() {
        super(HttpStatus.BAD_REQUEST, "INVALID_OR_EXPIRED_TOKEN", "Verification link is invalid or has expired");
    }
}
