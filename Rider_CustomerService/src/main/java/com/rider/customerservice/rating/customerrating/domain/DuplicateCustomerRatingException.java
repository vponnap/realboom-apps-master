package com.rider.customerservice.rating.customerrating.domain;

/** The ride already has a customer rating (raised by the storage's unique constraint on the ride). */
public class DuplicateCustomerRatingException extends RuntimeException {

    public DuplicateCustomerRatingException(String rideId) {
        super("Ride " + rideId + " already has a customer rating");
    }
}
