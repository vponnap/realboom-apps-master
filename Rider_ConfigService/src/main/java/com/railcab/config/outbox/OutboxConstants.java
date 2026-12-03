package com.railcab.config.outbox;

/** Fixed values of the change-notification outbox. */
public final class OutboxConstants {

    private OutboxConstants() {
    }

    /** Event type of a change notification. */
    public static final String EVENT_CONFIG_CHANGED = "CONFIG_CHANGED";

    /** Lease length of the outbox relay lock. */
    public static final long RELAY_LOCK_TTL_MS = 30_000;
}
