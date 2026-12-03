package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class MaxPhotosExceededException extends ApiException {
    public MaxPhotosExceededException(int maxPhotos) {
        super(HttpStatus.BAD_REQUEST, "MAX_PHOTOS_EXCEEDED", "A profile may have at most " + maxPhotos + " photos",
                new Object[]{maxPhotos});
    }
}
