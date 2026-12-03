package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The customer already belongs to a different franchise; a customer's franchise is never overwritten. */
public class FranchiseAlreadySetException extends ApiException {
    public FranchiseAlreadySetException() {
        super(HttpStatus.BAD_REQUEST, "FRANCHISE_ALREADY_SET", "This customer already belongs to a different franchise");
    }
}
