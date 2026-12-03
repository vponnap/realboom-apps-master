package com.railcab.reports.generation.exception;

public class ConfigMissingException extends RuntimeException {
    private final String code;
    public ConfigMissingException(String message, String code) {
        super(message);
        this.code = code;
    }
    public String getCode() { return code; }
}
