package com.rider.rideservice.repository.jpa;

import com.rider.rideservice.entity.TripHistoryEntity;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.security.TenantAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** JPA/Postgres adapter for {@link TripHistoryRepository}. */
@Repository
@RequiredArgsConstructor
class TripHistoryRepositoryImpl implements TripHistoryRepository {

    private final JpaTripHistoryRepository jpaRepository;

    @Override
    public TripHistoryEntity save(TripHistoryEntity history) {
        return jpaRepository.save(history);
    }

    @Override
    public Optional<TripHistoryEntity> findByRideId(String rideId) {
        return jpaRepository.findByRideId(rideId).filter(history -> TenantAccess.canSee(history.getTenantId()));
    }
}
