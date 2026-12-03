package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidInterestStateException extends ApiException {
    public InvalidInterestStateException(String message, String messageKey) {
        super(HttpStatus.CONFLICT, "INVALID_INTEREST_STATE", message, messageKey, null);
    }
}
