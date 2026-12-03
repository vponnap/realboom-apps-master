package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InterestAccessDeniedException extends ApiException {
    public InterestAccessDeniedException(String message, String messageKey) {
        super(HttpStatus.FORBIDDEN, "INTEREST_ACCESS_DENIED", message, messageKey, null);
    }
}
