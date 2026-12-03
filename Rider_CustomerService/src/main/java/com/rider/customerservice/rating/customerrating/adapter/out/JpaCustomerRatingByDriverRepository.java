package com.rider.customerservice.rating.customerrating.adapter.out;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Spring Data binding for {@code customer_rating_by_driver}; used only by {@link CustomerRatingRepositoryAdapter}. */
interface JpaCustomerRatingByDriverRepository extends JpaRepository<CustomerRatingByDriverEntity, String> {

    boolean existsByRideId(String rideId);

    Optional<CustomerRatingByDriverEntity> findByRideId(String rideId);
}
