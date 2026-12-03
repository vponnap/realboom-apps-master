package com.rider.rideservice.chat.dto;

import java.time.LocalDateTime;

/** Ported verbatim from the monolith's booking.chat.ChatMessageDto — the send-response /
 * history-item shape. */
public record ChatMessageDto(
        String id,
        String rideId,
        String senderId,
        String senderRole,
        String message,
        LocalDateTime timestamp
) {
}
