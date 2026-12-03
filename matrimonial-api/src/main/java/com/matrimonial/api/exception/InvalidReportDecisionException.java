package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidReportDecisionException extends ApiException {
    public InvalidReportDecisionException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_REPORT_DECISION", message);
    }
}
