package com.rider.rideservice.chat.repository.jpa;

import com.rider.rideservice.chat.entity.ChatEntryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Spring Data JPA binding for {@code ride_chat_entries}. Not injected directly — see {@link ChatEntryRepositoryImpl}. */
interface JpaChatEntryRepository extends JpaRepository<ChatEntryEntity, String> {
    List<ChatEntryEntity> findByRideIdOrderByTimestampAsc(String rideId);
}
