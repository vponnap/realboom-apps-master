package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class PlatformConfigOptionNotFoundException extends ApiException {
    public PlatformConfigOptionNotFoundException() {
        super(HttpStatus.NOT_FOUND, "PLATFORM_CONFIG_OPTION_NOT_FOUND", "Platform config option not found");
    }
}
