package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** A fee is recorded as collected, but the agent has not confirmed that they collected it. */
public class ConsentRequiredException extends ApiException {
    public ConsentRequiredException() {
        super(HttpStatus.BAD_REQUEST, "CONSENT_REQUIRED", "Confirm that you collected the amount before adding the customer");
    }
}
