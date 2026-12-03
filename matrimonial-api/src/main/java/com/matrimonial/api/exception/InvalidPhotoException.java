package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidPhotoException extends ApiException {
    public InvalidPhotoException(String message, String messageKey) {
        super(HttpStatus.BAD_REQUEST, "INVALID_PHOTO", message, messageKey, null);
    }

    public InvalidPhotoException(String message, String messageKey, Object[] messageArgs) {
        super(HttpStatus.BAD_REQUEST, "INVALID_PHOTO", message, messageKey, messageArgs);
    }
}
