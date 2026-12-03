package com.rider.rideservice.chat.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * NEW (not in the monolith): the monolith's ChatController took the client-supplied
 * senderId/senderRole straight off the request body (ChatMessageDto) with no cross-check
 * against who was actually calling. This microservice tightens that — senderId/senderRole
 * are derived server-side from the authenticated JWT principal (see ChatService), so the
 * client only ever supplies the message text itself.
 */
public record SendChatMessageRequest(
        @NotBlank String message
) {
}
