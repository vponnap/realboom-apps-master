package com.railcab.reports.generation.exception;

public class ReportsExecutionException extends RuntimeException {
    private final String code;
    public ReportsExecutionException(String message, String code) {
        super(message);
        this.code = code;
    }
    public String getCode() { return code; }
}
