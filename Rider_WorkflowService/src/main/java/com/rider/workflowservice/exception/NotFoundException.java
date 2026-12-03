package com.rider.workflowservice.exception;

/** Ported from Rider_PricingService's exception.NotFoundException. */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
