package com.rider.rideservice.repository.jpa;

import com.rider.rideservice.entity.RideInboxEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data binding for {@code ride_inbox_events}. Not injected directly — see {@link RideInboxRepositoryImpl}. */
interface JpaRideInboxRepository extends JpaRepository<RideInboxEventEntity, String> {
}
