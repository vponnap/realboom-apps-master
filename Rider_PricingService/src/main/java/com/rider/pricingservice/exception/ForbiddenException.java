package com.rider.pricingservice.exception;

/** The caller may see the record but not change it (for example an organization admin editing a shared row). */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
