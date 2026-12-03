package com.rider.dispatchservice.driver.repository;

import com.rider.dispatchservice.driver.model.DriverRideRequestEventEntity;
import com.rider.dispatchservice.driver.model.RideRequestEventType;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for the {@code driver_ride_request_events} table. Database-agnostic
 * by design: implementations (e.g. {@code jpa.DriverRideRequestEventRepositoryImpl}) own
 * the storage-specific details, so callers can swap the backing store without touching
 * the service layer.
 */
public interface DriverRideRequestEventRepository {

    DriverRideRequestEventEntity save(DriverRideRequestEventEntity event);

    List<DriverRideRequestEventEntity> findByRideIdAndDriverIdOrderByCreatedAtDesc(String rideId, String driverId);

    Optional<DriverRideRequestEventEntity> findFirstByRideIdAndDriverIdAndEventTypeOrderByCreatedAtDesc(
            String rideId, String driverId, RideRequestEventType eventType);

    /**
     * OFFERED rows created in {@code [since, cutoff)} with no answer for the same ride and driver: the offers the
     * sweep has to expire. Not limited to an organization: the sweep is a background job.
     */
    List<DriverRideRequestEventEntity> findUnansweredOffers(LocalDateTime since, LocalDateTime cutoff);

    /** Every event for a ride, oldest first. */
    List<DriverRideRequestEventEntity> findByRideIdOrderByCreatedAtAsc(String rideId);

    long countByDriverIdAndEventType(String driverId, RideRequestEventType eventType);

    /**
     * Aggregated per-(driver, event type) counts, grouped in the database. Each row is
     * {@code [String driverId, RideRequestEventType eventType, Long count]}; (driver, type)
     * pairs with no events are simply absent.
     */
    List<Object[]> countByDriverIdInGroupByDriverIdAndEventType(Collection<String> driverIds);
}
