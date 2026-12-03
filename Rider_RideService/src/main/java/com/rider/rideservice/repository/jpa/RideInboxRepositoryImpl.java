package com.rider.rideservice.repository.jpa;

import com.rider.rideservice.entity.RideInboxEventEntity;
import com.rider.rideservice.repository.RideInboxRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

import java.time.Instant;

/** JPA/Postgres adapter for {@link RideInboxRepository}; the primary key makes a second record of an id fail. */
@Repository
@RequiredArgsConstructor
class RideInboxRepositoryImpl implements RideInboxRepository {

    private final JpaRideInboxRepository jpaRepository;

    @Override
    public boolean contains(String eventId) {
        return jpaRepository.existsById(eventId);
    }

    @Override
    public boolean record(String eventId, String topic, String rideId, Instant receivedAt) {
        if (jpaRepository.existsById(eventId)) {
            return false;
        }
        try {
            jpaRepository.saveAndFlush(new RideInboxEventEntity(eventId, topic, rideId, receivedAt));
            return true;
        } catch (DataIntegrityViolationException e) {
            return false;
        }
    }
}
