package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class SuccessStoryNotFoundException extends ApiException {
    public SuccessStoryNotFoundException() {
        super(HttpStatus.NOT_FOUND, "SUCCESS_STORY_NOT_FOUND", "Success story not found");
    }
}
