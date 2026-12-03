package com.rider.locationservice.shared.exception;

/** Equivalent of the monolith's BookingException — a client-caused 400. */
public class LocationServiceException extends RuntimeException {

    public LocationServiceException(String message) {
        super(message);
    }
}
