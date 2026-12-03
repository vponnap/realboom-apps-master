package com.rider.rideservice.chat.entity;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * JPA mapping of a ride's chat header row — one row per ride that has ever had a chat
 * message, backing `ride_chats`. Ported from the monolith's
 * booking.chat.persistence.jpa.RideChatEntity (that service also had a Mongo adapter behind
 * the same port; this microservice only ever runs on Postgres/JPA, so only that half of the
 * port is ported here). The messages themselves live in the child table ChatEntryEntity,
 * FK'd back here — see ChatService for the direct-insert append path (mirrors how
 * RideRequestEntity's lifecycle history is appended by RideLifecycleLogger rather than via
 * an ORM collection mapping).
 */
@Entity
@Table(name = "ride_chats")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RideChatEntity {
    @JsonPropertyDescription("Ride this chat header belongs to — also the PK, one row per ride.")
    @Id
    private String rideId;
    @JsonPropertyDescription("Timestamp of the most recent message, bumped on every send.")
    private LocalDateTime lastUpdated;
}
