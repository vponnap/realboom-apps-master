package com.rider.customerservice.rating.customerrating.domain;

import java.util.Set;

/** Fixed values of the "driver rates the customer" feature. */
public final class CustomerRatingConstants {

    /** Allowed star range of a customer rating (inclusive). */
    public static final int MIN_RATING = 1;
    public static final int MAX_RATING = 5;
    /** Longest comment a driver may leave. */
    public static final int MAX_COMMENT_LENGTH = 500;

    /**
     * Rider_RideService statuses ({@code RideStatus}) in which the trip itself is over, so the driver may rate the
     * customer: completed, waiting for (cash) payment confirmation, paid, closed, or completed with a failed payment.
     */
    public static final Set<String> FINISHED_RIDE_STATUSES = Set.of(
            "RIDE_COMPLETED", "PAYMENT_PENDING", "PAYMENT_COMPLETED", "CLOSED", "PAYMENT_FAILED");

    public static final String MSG_NOT_A_DRIVER = "Only a driver can rate a rider.";
    public static final String MSG_NOT_THE_RIDES_DRIVER = "You can only rate the rider of a ride you drove.";
    public static final String MSG_RIDE_NOT_FINISHED = "You can rate the rider once the ride is completed.";
    public static final String MSG_ALREADY_RATED = "You have already rated this rider for this ride.";
    public static final String MSG_RIDE_NOT_FOUND = "Ride not found: ";

    private CustomerRatingConstants() {
    }
}
