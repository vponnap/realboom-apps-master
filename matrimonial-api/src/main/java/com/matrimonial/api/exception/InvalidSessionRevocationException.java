package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidSessionRevocationException extends ApiException {
    public InvalidSessionRevocationException() {
        super(HttpStatus.BAD_REQUEST, "INVALID_SESSION_REVOCATION",
                "Can't revoke your own current session this way - sign out instead");
    }
}
