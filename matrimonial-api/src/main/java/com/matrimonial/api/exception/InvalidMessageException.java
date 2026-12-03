package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidMessageException extends ApiException {
    public InvalidMessageException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_MESSAGE", message);
    }
}
