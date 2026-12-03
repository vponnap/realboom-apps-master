package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class MutualMatchNotFoundException extends ApiException {
    public MutualMatchNotFoundException() {
        super(HttpStatus.NOT_FOUND, "MUTUAL_MATCH_NOT_FOUND", "Match not found");
    }
}
