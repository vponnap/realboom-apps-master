package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidInterestException extends ApiException {
    public InvalidInterestException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_INTEREST", message);
    }
}
