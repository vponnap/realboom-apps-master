package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class ProfileNotFoundException extends ApiException {
    public ProfileNotFoundException() {
        super(HttpStatus.NOT_FOUND, "PROFILE_NOT_FOUND", "Profile not found");
    }
}
