package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/**
 * A customer with this mobile number already exists in the organization. The number and the existing customer are not named, so the
 * message cannot be used to find out who is registered.
 */
public class DuplicateMobileException extends ApiException {
    public DuplicateMobileException() {
        super(HttpStatus.CONFLICT, "DUPLICATE_MOBILE", "A customer with this mobile number is already registered");
    }
}
