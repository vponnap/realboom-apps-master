package com.rider.rideservice.shared.exception;

import org.springframework.http.HttpStatus;

/**
 * A ride rule refused the request with a code the apps handle ({@link RideErrorCodes}). Mapped by
 * {@link GlobalExceptionHandler} to {@link #getStatus()} with the code in {@code errorCode} and, for the distance rules,
 * {@code distanceMeters}/{@code radiusMeters} next to it in the standard envelope.
 */
public class RideRuleException extends RuntimeException {

    private final HttpStatus status;
    private final String errorCode;
    private final Integer distanceMeters;
    private final Integer radiusMeters;

    public RideRuleException(HttpStatus status, String errorCode, String message) {
        this(status, errorCode, message, null, null);
    }

    public RideRuleException(HttpStatus status, String errorCode, String message, Integer distanceMeters,
                             Integer radiusMeters) {
        super(message);
        this.status = status;
        this.errorCode = errorCode;
        this.distanceMeters = distanceMeters;
        this.radiusMeters = radiusMeters;
    }

    /** 409 RIDE_INVALID_STATE with the given message. */
    public static RideRuleException invalidState(String message) {
        return new RideRuleException(HttpStatus.CONFLICT, RideErrorCodes.RIDE_INVALID_STATE, message);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public Integer getDistanceMeters() {
        return distanceMeters;
    }

    public Integer getRadiusMeters() {
        return radiusMeters;
    }
}
