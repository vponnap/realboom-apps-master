package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The customer has no agent to rate, or the proposal is not theirs or has not ended. */
public class RatingNotAllowedException extends ApiException {
    public RatingNotAllowedException() {
        super(HttpStatus.BAD_REQUEST, "RATING_NOT_ALLOWED", "You can rate your agent only when you have one, and a proposal only after it has ended");
    }
}
