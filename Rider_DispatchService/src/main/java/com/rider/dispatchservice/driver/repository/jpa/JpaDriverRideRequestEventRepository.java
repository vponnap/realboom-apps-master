package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverRideRequestEventEntity;
import com.rider.dispatchservice.driver.model.RideRequestEventType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA binding for {@code driver_ride_request_events}. Not injected directly —
 * see {@link DriverRideRequestEventRepositoryImpl}.
 */
interface JpaDriverRideRequestEventRepository extends JpaRepository<DriverRideRequestEventEntity, String> {

    List<DriverRideRequestEventEntity> findByRideIdAndDriverIdOrderByCreatedAtDesc(String rideId, String driverId);

    Optional<DriverRideRequestEventEntity> findFirstByRideIdAndDriverIdAndEventTypeOrderByCreatedAtDesc(
            String rideId, String driverId, RideRequestEventType eventType);

    @Query("SELECT o FROM DriverRideRequestEventEntity o "
            + "WHERE o.eventType = com.rider.dispatchservice.driver.model.RideRequestEventType.OFFERED "
            + "AND o.createdAt >= :since AND o.createdAt < :cutoff "
            + "AND NOT EXISTS (SELECT 1 FROM DriverRideRequestEventEntity a "
            + "WHERE a.rideId = o.rideId AND a.driverId = o.driverId "
            + "AND a.eventType <> com.rider.dispatchservice.driver.model.RideRequestEventType.OFFERED)")
    List<DriverRideRequestEventEntity> findUnansweredOffers(@Param("since") LocalDateTime since,
                                                            @Param("cutoff") LocalDateTime cutoff);

    List<DriverRideRequestEventEntity> findByRideIdOrderByCreatedAtAsc(String rideId);

    long countByDriverIdAndEventType(String driverId, RideRequestEventType eventType);

    @Query("SELECT e.driverId, e.eventType, COUNT(e) FROM DriverRideRequestEventEntity e "
            + "WHERE e.driverId IN :driverIds GROUP BY e.driverId, e.eventType")
    List<Object[]> countByDriverIdInGroupByDriverIdAndEventType(@Param("driverIds") Collection<String> driverIds);
}
