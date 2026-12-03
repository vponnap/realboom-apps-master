package com.rider.rideservice.repository.jpa;

import com.rider.rideservice.entity.RideLifecycleEntryEntity;
import com.rider.rideservice.repository.RideLifecycleEntryRepository;
import com.rider.rideservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link RideLifecycleEntryRepository}. */
@Repository
@RequiredArgsConstructor
class RideLifecycleEntryRepositoryImpl implements RideLifecycleEntryRepository {

    private final JpaRideLifecycleEntryRepository jpaRepository;

    @Override
    public RideLifecycleEntryEntity save(RideLifecycleEntryEntity entry) {
        return jpaRepository.save(entry);
    }

    @Override
    public List<RideLifecycleEntryEntity> findByRideIdOrderByOccurredAtAsc(String rideId) {
        return jpaRepository.findByRideIdOrderByOccurredAtAsc(rideId).stream()
                .filter(entry -> TenantAccess.canSee(entry.getTenantId()))
                .toList();
    }

    @Override
    public Optional<RideLifecycleEntryEntity> findLatestByRideId(String rideId) {
        return jpaRepository.findFirstByRideIdOrderByOccurredAtDesc(rideId)
                .filter(entry -> TenantAccess.canSee(entry.getTenantId()));
    }
}
