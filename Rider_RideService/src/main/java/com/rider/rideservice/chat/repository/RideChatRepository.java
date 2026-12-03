package com.rider.rideservice.chat.repository;

import com.rider.rideservice.chat.entity.RideChatEntity;

import java.util.Optional;

/**
 * Persistence port for the {@code ride_chats} header table — see ChatService.
 * Database-agnostic; see {@code jpa.RideChatRepositoryImpl} for the current backing implementation.
 */
public interface RideChatRepository {

    RideChatEntity save(RideChatEntity chat);

    Optional<RideChatEntity> findById(String rideId);
}
