package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class PhotoNotFoundException extends ApiException {
    public PhotoNotFoundException() {
        super(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND", "Photo not found");
    }
}
