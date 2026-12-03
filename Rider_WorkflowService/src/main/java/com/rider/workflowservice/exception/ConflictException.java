package com.rider.workflowservice.exception;

/** The request conflicts with the current state of the resource (for example it was already decided). Mapped to a 409. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
