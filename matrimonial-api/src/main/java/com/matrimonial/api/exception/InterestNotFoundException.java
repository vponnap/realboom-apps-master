package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InterestNotFoundException extends ApiException {
    public InterestNotFoundException() {
        super(HttpStatus.NOT_FOUND, "INTEREST_NOT_FOUND", "Interest not found");
    }
}
