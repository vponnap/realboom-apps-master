package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidMatchingWeightsException extends ApiException {
    public InvalidMatchingWeightsException() {
        super(HttpStatus.BAD_REQUEST, "INVALID_MATCHING_WEIGHTS", "The seven match weights must sum to 1.0");
    }
}
