package com.railcab.franchise.domain.eventtype;

/** Fixed values of the event type catalog. */
public final class EventTypeConstants {

    /** Legacy catalog rows without an organization belong only to this organization. */
    public static final String DEFAULT_TENANT_ID = "default";

    /** An event type code: upper case letters, digits and underscores (as commission_plan.event_type). */
    public static final String CODE_PATTERN = "^[A-Z0-9_]{1,60}$";

    /** An application code of UAM's application catalogue. */
    public static final String APPLICATION_CODE_PATTERN = "^[A-Z0-9_]{1,100}$";

    public static final int MAX_DESCRIPTION = 300;

    /** Error code of a refusal because an event type is not in the catalog (or switched off where that matters). */
    public static final String UNKNOWN_EVENT_TYPE_CODE = "UNKNOWN_EVENT_TYPE";

    /** Audit subject of a catalog change. */
    public static final String AUDIT_SUBJECT = "EVENT_TYPE";

    private EventTypeConstants() {
    }
}
