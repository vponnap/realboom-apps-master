package com.rider.onboardingservice.exception;

/** 409-mapped exception — e.g. editing a schema version that is no longer DRAFT. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
