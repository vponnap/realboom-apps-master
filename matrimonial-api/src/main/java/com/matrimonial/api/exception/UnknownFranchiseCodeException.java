package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The franchise code a person typed does not belong to an active franchise that offers this application (usually a typo). */
public class UnknownFranchiseCodeException extends ApiException {
    public UnknownFranchiseCodeException() {
        super(HttpStatus.BAD_REQUEST, "UNKNOWN_FRANCHISE_CODE", "Unknown franchise code");
    }
}
