package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The franchise a customer is added under is missing (the caller belongs to several) or is not one of the caller's franchises. */
public class InvalidFranchiseSelectionException extends ApiException {
    public InvalidFranchiseSelectionException() {
        super(HttpStatus.BAD_REQUEST, "FRANCHISE_SELECTION_INVALID",
                "Choose which of your franchises the customer belongs to (franchiseId must be one of yours)");
    }
}
