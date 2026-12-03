package com.rider.rideservice.chat.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Payload broadcast on /topic/rides/{rideId}/call. Mirrors the event shape the monolith's
 * CallController sent as a raw Map (`event`, `rideId`, `callerRole`) — turned into a typed
 * DTO here for a stable client contract. See README "WebSocket contract".
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CallEventMessage {
    /** call_invite | call_declined | call_answered | call_ended */
    private String event;
    private String rideId;
    /** Role of the party that triggered this event: CUSTOMER or DRIVER. */
    private String actorRole;
}
