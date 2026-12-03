package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidSuccessStoryException extends ApiException {
    public InvalidSuccessStoryException(String message, String messageKey) {
        super(HttpStatus.BAD_REQUEST, "INVALID_SUCCESS_STORY", message, messageKey, null);
    }
}
