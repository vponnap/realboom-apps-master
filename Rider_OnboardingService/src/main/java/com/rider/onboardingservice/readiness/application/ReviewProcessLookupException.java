package com.rider.onboardingservice.readiness.application;

/** The workflow engine could not say whether a process exists (outage, error or no answer in time). */
public class ReviewProcessLookupException extends RuntimeException {

    private final boolean timeout;

    public ReviewProcessLookupException(String message, boolean timeout, Throwable cause) {
        super(message, cause);
        this.timeout = timeout;
    }

    /** True when the cause was a timeout rather than a refusal or an error. */
    public boolean isTimeout() {
        return timeout;
    }
}
