package com.rider.workflowservice.exception;

/** The caller is signed in but is not allowed to act on this task. Mapped to a 403. */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
