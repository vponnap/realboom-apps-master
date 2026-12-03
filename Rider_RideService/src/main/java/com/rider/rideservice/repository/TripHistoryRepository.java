package com.rider.rideservice.repository;

import com.rider.rideservice.entity.TripHistoryEntity;

import java.util.Optional;

/**
 * Persistence port for the {@code trip_history} read-model table — see RideService#syncTripHistory.
 * Database-agnostic; see {@code jpa.TripHistoryRepositoryImpl} for the current backing implementation.
 */
public interface TripHistoryRepository {

    TripHistoryEntity save(TripHistoryEntity history);

    Optional<TripHistoryEntity> findByRideId(String rideId);
}
