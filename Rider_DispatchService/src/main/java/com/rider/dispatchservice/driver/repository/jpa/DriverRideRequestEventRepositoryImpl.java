package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverRideRequestEventEntity;
import com.rider.dispatchservice.driver.model.RideRequestEventType;
import com.rider.dispatchservice.driver.repository.DriverRideRequestEventRepository;
import com.rider.dispatchservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link DriverRideRequestEventRepository}. */
@Repository
@RequiredArgsConstructor
class DriverRideRequestEventRepositoryImpl implements DriverRideRequestEventRepository {

    private final JpaDriverRideRequestEventRepository jpaRepository;

    @Override
    public DriverRideRequestEventEntity save(DriverRideRequestEventEntity event) {
        return jpaRepository.save(event);
    }

    @Override
    public List<DriverRideRequestEventEntity> findByRideIdAndDriverIdOrderByCreatedAtDesc(String rideId, String driverId) {
        return visibleOnly(jpaRepository.findByRideIdAndDriverIdOrderByCreatedAtDesc(rideId, driverId));
    }

    @Override
    public Optional<DriverRideRequestEventEntity> findFirstByRideIdAndDriverIdAndEventTypeOrderByCreatedAtDesc(
            String rideId, String driverId, RideRequestEventType eventType) {
        return jpaRepository.findFirstByRideIdAndDriverIdAndEventTypeOrderByCreatedAtDesc(rideId, driverId, eventType)
                .filter(event -> TenantAccess.canSee(event.getTenantId()));
    }

    @Override
    public List<DriverRideRequestEventEntity> findUnansweredOffers(LocalDateTime since, LocalDateTime cutoff) {
        return jpaRepository.findUnansweredOffers(since, cutoff);
    }

    @Override
    public List<DriverRideRequestEventEntity> findByRideIdOrderByCreatedAtAsc(String rideId) {
        return visibleOnly(jpaRepository.findByRideIdOrderByCreatedAtAsc(rideId));
    }

    @Override
    public long countByDriverIdAndEventType(String driverId, RideRequestEventType eventType) {
        return jpaRepository.countByDriverIdAndEventType(driverId, eventType);
    }

    @Override
    public List<Object[]> countByDriverIdInGroupByDriverIdAndEventType(Collection<String> driverIds) {
        return jpaRepository.countByDriverIdInGroupByDriverIdAndEventType(driverIds);
    }

    /** Drops events of another organization from a result list (a no-op for backend callers and background jobs). */
    private static List<DriverRideRequestEventEntity> visibleOnly(List<DriverRideRequestEventEntity> events) {
        return events.stream().filter(event -> TenantAccess.canSee(event.getTenantId())).toList();
    }
}
