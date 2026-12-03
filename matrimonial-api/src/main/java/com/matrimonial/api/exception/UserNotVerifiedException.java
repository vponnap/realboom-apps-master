package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class UserNotVerifiedException extends ApiException {
    public UserNotVerifiedException() {
        super(HttpStatus.FORBIDDEN, "EMAIL_NOT_VERIFIED", "Please verify your email before logging in");
    }
}
