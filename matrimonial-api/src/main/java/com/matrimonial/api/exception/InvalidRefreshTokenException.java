package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/**
 * 401 rather than 400: the client's stored credential is what's unusable, and this is
 * exactly the signal a client should treat as "the session is over, show login" - the
 * one place it should give up instead of retrying.
 */
public class InvalidRefreshTokenException extends ApiException {
    public InvalidRefreshTokenException() {
        super(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Session has expired, please sign in again");
    }
}
