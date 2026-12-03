package com.rider.rideservice.serviceability;

/**
 * A booking refused because of where it is: mapped to HTTP 422 with {@link #getErrorCode()} in the {@code errorCode}
 * field of the error envelope (one of the codes in {@link ServiceabilityConstants}) and {@link #getDetails()}, when there are
 * any, in its {@code object} (for {@code RIDE_AREA_NOT_SERVED}: the place the customer can ask for service in).
 */
public class RideNotServiceableException extends RuntimeException {

    private final String errorCode;
    private final transient Object details;

    public RideNotServiceableException(String errorCode, String message) {
        this(errorCode, message, null);
    }

    public RideNotServiceableException(String errorCode, String message, Object details) {
        super(message);
        this.errorCode = errorCode;
        this.details = details;
    }

    public String getErrorCode() {
        return errorCode;
    }

    /** What the client needs to act on the refusal, or null. */
    public Object getDetails() {
        return details;
    }
}
