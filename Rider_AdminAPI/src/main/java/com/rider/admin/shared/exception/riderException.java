package com.rider.admin.shared.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class riderException extends RuntimeException {

    private final HttpStatus httpStatus;
    private final String errorCode;

    public riderException(String message, HttpStatus httpStatus, String errorCode) {
        super(message);
        this.httpStatus = httpStatus;
        this.errorCode = errorCode;
    }

    public riderException(String message, HttpStatus httpStatus) {
        this(message, httpStatus, null);
    }

    public static riderException notFound(String resource) {
        return new riderException(resource + " not found", HttpStatus.NOT_FOUND, "NOT_FOUND");
    }

    public static riderException badRequest(String message) {
        return new riderException(message, HttpStatus.BAD_REQUEST, "BAD_REQUEST");
    }

    public static riderException forbidden(String message) {
        return new riderException(message, HttpStatus.FORBIDDEN, "FORBIDDEN");
    }

    public static riderException conflict(String message) {
        return new riderException(message, HttpStatus.CONFLICT, "CONFLICT");
    }
}
