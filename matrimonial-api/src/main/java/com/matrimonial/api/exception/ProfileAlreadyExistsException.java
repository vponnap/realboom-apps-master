package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class ProfileAlreadyExistsException extends ApiException {
    public ProfileAlreadyExistsException() {
        super(HttpStatus.CONFLICT, "PROFILE_ALREADY_EXISTS", "A profile already exists for this account");
    }
}
