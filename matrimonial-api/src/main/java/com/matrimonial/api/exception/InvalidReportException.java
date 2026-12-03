package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidReportException extends ApiException {
    public InvalidReportException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_REPORT", message);
    }
}
