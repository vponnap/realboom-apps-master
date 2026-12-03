package com.rider.driverearningsservice.client.dto;

import java.util.Set;

/** Rider_RideService's real RideStatus enum values this service filters on (see RideStatus.java). */
public final class RideStatuses {
    private RideStatuses() {}

    public static final String RIDE_COMPLETED = "RIDE_COMPLETED";
    public static final String PAYMENT_PENDING = "PAYMENT_PENDING";
    public static final String PAYMENT_COMPLETED = "PAYMENT_COMPLETED";
    public static final String CLOSED = "CLOSED";
    public static final String CANCELLED = "CANCELLED";

    /** A ride that has actually finished and generated a fare — earnings-eligible. */
    public static final Set<String> COMPLETED_LIKE = Set.of(
            RIDE_COMPLETED, PAYMENT_PENDING, PAYMENT_COMPLETED, CLOSED);
}
