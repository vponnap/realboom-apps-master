package com.railcab.config.common;

import org.springframework.http.HttpStatus;

/** A failure with an HTTP status; {@link GlobalExceptionHandler} turns it into the response envelope. */
public class ConfigException extends RuntimeException {
    private final HttpStatus status;

    public ConfigException(String message) {
        super(message);
        this.status = HttpStatus.BAD_REQUEST;
    }

    public ConfigException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public static ConfigException notFound(String message) {
        return new ConfigException(message, HttpStatus.NOT_FOUND);
    }

    public static ConfigException conflict(String message) {
        return new ConfigException(message, HttpStatus.CONFLICT);
    }

    public static ConfigException unavailable(String message) {
        return new ConfigException(message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    public HttpStatus getStatus() {
        return status;
    }
}
