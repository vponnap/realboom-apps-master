package com.rider.rideservice.chat.repository.jpa;

import com.rider.rideservice.chat.entity.ChatEntryEntity;
import com.rider.rideservice.chat.repository.ChatEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.List;

/** JPA/Postgres adapter for {@link ChatEntryRepository}. */
@Repository
@RequiredArgsConstructor
class ChatEntryRepositoryImpl implements ChatEntryRepository {

    private final JpaChatEntryRepository jpaRepository;

    @Override
    public ChatEntryEntity save(ChatEntryEntity entry) {
        return jpaRepository.save(entry);
    }

    @Override
    public List<ChatEntryEntity> findByRideIdOrderByTimestampAsc(String rideId) {
        return jpaRepository.findByRideIdOrderByTimestampAsc(rideId);
    }
}
