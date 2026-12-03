package com.railcab.reports.datasources.exception;

public class DataSourceException extends RuntimeException {
    private final String code;
    public DataSourceException(String message, String code) {
        super(message);
        this.code = code;
    }
    public String getCode() { return code; }
}
