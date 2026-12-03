package com.rider.rideservice.repository.jpa;

import com.rider.rideservice.entity.TripHistoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/** Spring Data JPA binding for {@code trip_history}. Not injected directly — see {@link TripHistoryRepositoryImpl}. */
interface JpaTripHistoryRepository extends JpaRepository<TripHistoryEntity, String> {

    Optional<TripHistoryEntity> findByRideId(String rideId);
}
