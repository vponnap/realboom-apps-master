package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class PasswordLoginNotAvailableException extends ApiException {
    public PasswordLoginNotAvailableException() {
        super(HttpStatus.BAD_REQUEST, "PASSWORD_LOGIN_NOT_AVAILABLE",
                "This account uses Google sign-in; please log in with Google instead");
    }
}
