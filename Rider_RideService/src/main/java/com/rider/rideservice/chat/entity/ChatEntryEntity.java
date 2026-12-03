package com.rider.rideservice.chat.entity;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * JPA child-table row for one chat message — FK'd to `ride_chats` by rideId (direct insert
 * only, no ORM collection mapping). Ported verbatim (field-for-field) from the monolith's
 * booking.chat.persistence.jpa.ChatEntryEntity.
 */
@Entity
@Table(name = "ride_chat_entries")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatEntryEntity {
    @JsonPropertyDescription("DB-generated row id — distinct from messageId, which is the client-facing message identity.")
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @JsonPropertyDescription("FK to RideChatEntity/ride_requests, by ride id.")
    @Column(name = "ride_id", nullable = false)
    private String rideId;

    @JsonPropertyDescription("Client-facing message id (UUID minted by ChatService), echoed in ChatMessageDto.")
    private String messageId;
    @JsonPropertyDescription("Id of the sender — the ride's customerId or driverId.")
    private String senderId;
    @JsonPropertyDescription("CUSTOMER | DRIVER — resolved server-side, see RideParticipantAccess.")
    private String senderRole;

    @Column(columnDefinition = "text")
    private String message;

    @JsonPropertyDescription("Server time the message was saved.")
    private LocalDateTime timestamp;
}
