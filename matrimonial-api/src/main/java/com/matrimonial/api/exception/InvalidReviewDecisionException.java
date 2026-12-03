package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidReviewDecisionException extends ApiException {
    public InvalidReviewDecisionException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_REVIEW_DECISION", message);
    }
}
