package com.rider.customerservice.rating.customerrating.domain;

/**
 * The facts about a ride that decide whether its driver may rate its customer, as Rider_RideService (the owner) reports
 * them.
 *
 * @param status Rider_RideService {@code RideStatus} name
 */
public record RatedRide(String id, String customerId, String driverId, String status) {

    /** Whether the trip is over (see {@link CustomerRatingConstants#FINISHED_RIDE_STATUSES}). */
    public boolean isFinished() {
        return status != null && CustomerRatingConstants.FINISHED_RIDE_STATUSES.contains(status);
    }
}
