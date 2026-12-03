package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The action does not fit the complaint (already resolved, or a resolution is missing). */
public class InvalidComplaintException extends ApiException {
    public InvalidComplaintException() {
        super(HttpStatus.BAD_REQUEST, "INVALID_COMPLAINT", "That cannot be done to this complaint");
    }
}
