package com.rider.workflowservice.exception;

/** A service this one depends on (the document store) failed or refused. Mapped to a 502. */
public class BadGatewayException extends RuntimeException {
    public BadGatewayException(String message) {
        super(message);
    }
}
