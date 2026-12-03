package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.driver.model.DriverOnlineSessionEntity;
import com.rider.dispatchservice.driver.repository.DriverOnlineSessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** JPA/Postgres adapter for {@link DriverOnlineSessionRepository}. */
@Repository
@RequiredArgsConstructor
class DriverOnlineSessionRepositoryImpl implements DriverOnlineSessionRepository {

    private final JpaDriverOnlineSessionRepository jpaRepository;

    @Override
    public DriverOnlineSessionEntity save(DriverOnlineSessionEntity session) {
        return jpaRepository.save(session);
    }

    @Override
    public Optional<DriverOnlineSessionEntity> findOpen(String driverId) {
        return jpaRepository.findFirstByDriverIdAndEndedAtIsNull(driverId);
    }

    @Override
    public List<DriverOnlineSessionEntity> findOverlapping(String driverId, LocalDateTime from, LocalDateTime to) {
        return jpaRepository.findOverlapping(driverId, from, to);
    }
}
