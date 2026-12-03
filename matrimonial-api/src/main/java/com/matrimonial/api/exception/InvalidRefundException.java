package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** A refund that doesn't make sense against the payment it names - unpaid, or more than was charged. */
public class InvalidRefundException extends ApiException {
    public InvalidRefundException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_REFUND", message);
    }
}
