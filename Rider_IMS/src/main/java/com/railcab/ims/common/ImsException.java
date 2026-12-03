package com.railcab.ims.common;

import org.springframework.http.HttpStatus;

/**
 * Base of the error contract in §9.4. Every subtype maps to one fixed (status, type) pair; the
 * {@code type} is the stable machine-readable identifier RFC 9457 problem details carry, rendered
 * by {@link GlobalExceptionHandler}.
 */
public abstract class ImsException extends RuntimeException {
    protected ImsException(String message) {
        super(message);
    }

    public abstract HttpStatus status();

    public abstract String type();
}
