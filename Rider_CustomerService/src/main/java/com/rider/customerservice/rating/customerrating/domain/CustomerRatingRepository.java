package com.rider.customerservice.rating.customerrating.domain;

import java.util.Optional;

/** Port: storage of customer ratings given by drivers. */
public interface CustomerRatingRepository {

    /**
     * Stores a new rating.
     *
     * @throws DuplicateCustomerRatingException when the ride already has a rating (unique per ride)
     */
    CustomerRating save(CustomerRating rating);

    /** Whether the ride already has a rating, in any organization (ride ids are unique platform-wide). */
    boolean existsForRide(String rideId);

    /** The ride's rating, when it is within the caller's organization. */
    Optional<CustomerRating> findByRideId(String rideId);
}
