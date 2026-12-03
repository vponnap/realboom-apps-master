package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class DuplicateCreditPackException extends ApiException {
    public DuplicateCreditPackException() {
        super(HttpStatus.CONFLICT, "DUPLICATE_CREDIT_PACK", "An active pack with this name already exists");
    }
}
