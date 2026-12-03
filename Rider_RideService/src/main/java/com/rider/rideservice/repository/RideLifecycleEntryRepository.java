package com.rider.rideservice.repository;

import com.rider.rideservice.entity.RideLifecycleEntryEntity;

import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@code ride_lifecycle_entries} append-only audit trail — see
 * RideLifecycleLogger. Database-agnostic; see {@code jpa.RideLifecycleEntryRepositoryImpl}
 * for the current backing implementation.
 */
public interface RideLifecycleEntryRepository {

    RideLifecycleEntryEntity save(RideLifecycleEntryEntity entry);

    List<RideLifecycleEntryEntity> findByRideIdOrderByOccurredAtAsc(String rideId);

    /** The ride's most recent entry, without loading its history. */
    Optional<RideLifecycleEntryEntity> findLatestByRideId(String rideId);
}
