package com.matrimonial.api.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public abstract class ApiException extends RuntimeException {

    private final HttpStatus httpStatus;
    private final String errorCode;

    /**
     * Key GlobalExceptionHandler looks up in the message bundles to produce a translated
     * client-facing message; falls back to the literal message below when no bundle entry
     * exists for the current locale (e.g. deliberately untranslated ops-only exceptions).
     * Defaults to errorCode, which is enough for any exception with exactly one message
     * variant - only exceptions reused across multiple distinct messages (e.g. a resource's
     * several validation rules) need to pass an explicit key that differs from errorCode.
     */
    private final String messageKey;

    /**
     * MessageFormat-style {0}, {1}... arguments for the bundle entry above - null when the
     * translated message needs no interpolation.
     */
    private final Object[] messageArgs;

    protected ApiException(HttpStatus httpStatus, String errorCode, String message) {
        this(httpStatus, errorCode, message, errorCode, null);
    }

    protected ApiException(HttpStatus httpStatus, String errorCode, String message, Object[] messageArgs) {
        this(httpStatus, errorCode, message, errorCode, messageArgs);
    }

    protected ApiException(HttpStatus httpStatus, String errorCode, String message, String messageKey, Object[] messageArgs) {
        super(message);
        this.httpStatus = httpStatus;
        this.errorCode = errorCode;
        this.messageKey = messageKey;
        this.messageArgs = messageArgs;
    }
}
