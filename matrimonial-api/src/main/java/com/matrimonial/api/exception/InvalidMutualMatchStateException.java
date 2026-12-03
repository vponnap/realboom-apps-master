package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidMutualMatchStateException extends ApiException {
    public InvalidMutualMatchStateException() {
        super(HttpStatus.CONFLICT, "INVALID_MUTUAL_MATCH_STATE", "This match has already been unmatched");
    }
}
