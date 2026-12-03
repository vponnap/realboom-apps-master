package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The customer already gave this agent a rating for this proposal. */
public class RatingAlreadyGivenException extends ApiException {
    public RatingAlreadyGivenException() {
        super(HttpStatus.CONFLICT, "RATING_ALREADY_GIVEN", "You have already rated this");
    }
}
