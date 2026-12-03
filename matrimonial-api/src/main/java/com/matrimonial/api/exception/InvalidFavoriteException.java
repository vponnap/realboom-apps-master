package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidFavoriteException extends ApiException {
    public InvalidFavoriteException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_FAVORITE", message);
    }
}
