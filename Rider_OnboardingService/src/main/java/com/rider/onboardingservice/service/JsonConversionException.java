package com.rider.onboardingservice.service;

/** Wraps a Jackson (de)serialization failure against a JSONB column's raw String content. */
public class JsonConversionException extends RuntimeException {
    public JsonConversionException(String message, Throwable cause) {
        super(message, cause);
    }
}
