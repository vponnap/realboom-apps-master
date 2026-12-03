package com.rider.rideservice.chat.repository;

import com.rider.rideservice.chat.entity.ChatEntryEntity;

import java.util.List;

/**
 * Persistence port for the {@code ride_chat_entries} message table — see ChatService.
 * Database-agnostic; see {@code jpa.ChatEntryRepositoryImpl} for the current backing implementation.
 */
public interface ChatEntryRepository {

    ChatEntryEntity save(ChatEntryEntity entry);

    List<ChatEntryEntity> findByRideIdOrderByTimestampAsc(String rideId);
}
