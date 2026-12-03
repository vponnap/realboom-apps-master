package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class MutualMatchAccessDeniedException extends ApiException {
    public MutualMatchAccessDeniedException() {
        super(HttpStatus.FORBIDDEN, "MUTUAL_MATCH_ACCESS_DENIED", "You are not part of this match");
    }
}
