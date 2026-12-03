package com.rider.rideservice.events;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * One message of {@code nms-voice-responses}: {@code {eventId, entityType, entityId, eventCode, digit, outcome,
 * occurredAt, tenantId}} (digit "1" | "2" | null; outcome ANSWERED | NO_ANSWER | FAILED; tenantId optional). One call
 * can produce several messages (a status message and a digits message), each with its own {@code eventId}. Unknown
 * fields are ignored.
 */
public record VoiceResponseEvent(String eventId, String entityType, String entityId, String eventCode, String digit,
                                 String outcome, String occurredAt, String tenantId) {

    /** Reads the JSON body; missing or null fields become null, values are trimmed. */
    public static VoiceResponseEvent from(JsonNode json) {
        return new VoiceResponseEvent(text(json, VoiceResponseConstants.FIELD_EVENT_ID),
                text(json, VoiceResponseConstants.FIELD_ENTITY_TYPE), text(json, VoiceResponseConstants.FIELD_ENTITY_ID),
                text(json, VoiceResponseConstants.FIELD_EVENT_CODE), text(json, VoiceResponseConstants.FIELD_DIGIT),
                text(json, VoiceResponseConstants.FIELD_OUTCOME), text(json, VoiceResponseConstants.FIELD_OCCURRED_AT),
                text(json, VoiceResponseConstants.FIELD_TENANT_ID));
    }

    /** True for an answer about a ride's early-drop confirmation call, with an event id and a ride id. */
    public boolean isRideEarlyDropAnswer() {
        return hasText(eventId) && hasText(entityId)
                && VoiceResponseConstants.ENTITY_TYPE_RIDE.equalsIgnoreCase(entityType)
                && VoiceResponseConstants.EVENT_CODE_EARLY_DROP_CONFIRM_CALL.equalsIgnoreCase(eventCode);
    }

    /** True when the message carries a digit (only those can decide anything; status messages never do). */
    public boolean hasDigit() {
        return hasText(digit);
    }

    private static String text(JsonNode json, String field) {
        JsonNode node = json == null ? null : json.get(field);
        if (node == null || node.isNull()) {
            return null;
        }
        String value = node.asText().trim();
        return value.isEmpty() ? null : value;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
