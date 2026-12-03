package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidCustomerActivationException extends ApiException {
    public InvalidCustomerActivationException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_CUSTOMER_ACTIVATION", message);
    }
}
