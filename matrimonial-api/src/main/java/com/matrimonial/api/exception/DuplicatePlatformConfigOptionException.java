package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class DuplicatePlatformConfigOptionException extends ApiException {
    public DuplicatePlatformConfigOptionException() {
        super(HttpStatus.CONFLICT, "DUPLICATE_PLATFORM_CONFIG_OPTION", "An option with this value already exists in this category");
    }
}
