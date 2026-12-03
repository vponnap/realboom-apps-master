package com.rider.rideservice.chat.repository.jpa;

import com.rider.rideservice.chat.entity.RideChatEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA binding for {@code ride_chats}. Not injected directly — see {@link RideChatRepositoryImpl}. */
interface JpaRideChatRepository extends JpaRepository<RideChatEntity, String> {
}
