package com.rider.workflowservice.exception;

/** Ported from Rider_PricingService's exception.PricingException pattern — generic 400. */
public class WorkflowException extends RuntimeException {
    public WorkflowException(String message) {
        super(message);
    }
}
