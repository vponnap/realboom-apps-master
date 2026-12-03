package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InsufficientCreditsException extends ApiException {
    public InsufficientCreditsException() {
        super(HttpStatus.CONFLICT, "INSUFFICIENT_CREDITS", "You don't have enough credits for this action");
    }
}
