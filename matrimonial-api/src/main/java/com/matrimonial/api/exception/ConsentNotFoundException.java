package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** There is no consent for that purpose to withdraw. */
public class ConsentNotFoundException extends ApiException {
    public ConsentNotFoundException() {
        super(HttpStatus.NOT_FOUND, "CONSENT_NOT_FOUND", "No consent has been recorded for that purpose");
    }
}
