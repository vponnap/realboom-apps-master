package com.rider.rideservice.events;

/** Wire values of the {@code nms-voice-responses} topic Rider_NMS publishes (docs/RIDE_FLOW_FIXES_2026-11.md section 4). */
public final class VoiceResponseConstants {

    /** Topic of IVR answers. Released name: never change it. */
    public static final String TOPIC = "nms-voice-responses";
    /** Dead-letter topic of answers that kept failing. */
    public static final String DLT_TOPIC = TOPIC + ".DLT";

    public static final String ENTITY_TYPE_RIDE = "RIDE";
    public static final String EVENT_CODE_EARLY_DROP_CONFIRM_CALL = "EARLY_DROP_CONFIRM_CALL";
    /** The customer accepts the early drop. */
    public static final String DIGIT_ACCEPT = "1";
    /** The customer disputes the early drop. */
    public static final String DIGIT_DISPUTE = "2";

    // ---- JSON field names ----
    public static final String FIELD_EVENT_ID = "eventId";
    public static final String FIELD_ENTITY_TYPE = "entityType";
    public static final String FIELD_ENTITY_ID = "entityId";
    public static final String FIELD_EVENT_CODE = "eventCode";
    public static final String FIELD_DIGIT = "digit";
    public static final String FIELD_OUTCOME = "outcome";
    public static final String FIELD_OCCURRED_AT = "occurredAt";
    /** Optional: the organization of the call, checked against the ride's. */
    public static final String FIELD_TENANT_ID = "tenantId";

    private VoiceResponseConstants() {
    }
}
