package com.railcab.reports.datasources.exception;

public class ReportValidationException extends RuntimeException {

    private final String errorCode;
    private final Long allowed;
    private final Long found;

    public ReportValidationException(String errorCode, String message, Long allowed, Long found) {
        super(message);
        this.errorCode = errorCode;
        this.allowed = allowed;
        this.found = found;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Long getAllowed() {
        return allowed;
    }

    public Long getFound() {
        return found;
    }
}

