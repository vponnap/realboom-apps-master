package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidProfileDataException extends ApiException {
    public InvalidProfileDataException(String message, String messageKey) {
        super(HttpStatus.BAD_REQUEST, "INVALID_PROFILE_DATA", message, messageKey, null);
    }

    public InvalidProfileDataException(String message, String messageKey, Object[] messageArgs) {
        super(HttpStatus.BAD_REQUEST, "INVALID_PROFILE_DATA", message, messageKey, messageArgs);
    }
}
