package com.rider.rideservice.shared.exception;

/**
 * Too many wrong attempts (for example the start-ride OTP) — mapped to HTTP 429 with a
 * {@code Retry-After} header by {@link GlobalExceptionHandler}.
 */
public class TooManyAttemptsException extends RuntimeException {

    private final long retryAfterSeconds;

    public TooManyAttemptsException(String message, long retryAfterSeconds) {
        super(message);
        this.retryAfterSeconds = Math.max(1, retryAfterSeconds);
    }

    /** Seconds after which the caller may try again. */
    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
