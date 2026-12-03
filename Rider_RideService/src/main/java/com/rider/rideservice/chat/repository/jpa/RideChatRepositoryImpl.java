package com.rider.rideservice.chat.repository.jpa;

import com.rider.rideservice.chat.entity.RideChatEntity;
import com.rider.rideservice.chat.repository.RideChatRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/** JPA/Postgres adapter for {@link RideChatRepository}. */
@Repository
@RequiredArgsConstructor
class RideChatRepositoryImpl implements RideChatRepository {

    private final JpaRideChatRepository jpaRepository;

    @Override
    public RideChatEntity save(RideChatEntity chat) {
        return jpaRepository.save(chat);
    }

    @Override
    public Optional<RideChatEntity> findById(String rideId) {
        return jpaRepository.findById(rideId);
    }
}
