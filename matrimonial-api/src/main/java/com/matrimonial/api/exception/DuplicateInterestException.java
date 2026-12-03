package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class DuplicateInterestException extends ApiException {
    public DuplicateInterestException() {
        super(HttpStatus.CONFLICT, "DUPLICATE_INTEREST", "An interest already exists between these profiles");
    }
}
