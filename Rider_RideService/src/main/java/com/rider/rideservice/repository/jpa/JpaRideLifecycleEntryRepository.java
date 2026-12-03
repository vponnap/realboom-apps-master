package com.rider.rideservice.repository.jpa;

import com.rider.rideservice.entity.RideLifecycleEntryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA binding for {@code ride_lifecycle_entries}. Not injected directly —
 * see {@link RideLifecycleEntryRepositoryImpl}.
 */
interface JpaRideLifecycleEntryRepository extends JpaRepository<RideLifecycleEntryEntity, String> {

    List<RideLifecycleEntryEntity> findByRideIdOrderByOccurredAtAsc(String rideId);

    Optional<RideLifecycleEntryEntity> findFirstByRideIdOrderByOccurredAtDesc(String rideId);
}
