package com.rider.dispatchservice.events;

/** Fixed values of the Kafka event intake and the durable outbox. */
public final class EventConstants {

    private EventConstants() {
    }

    /** Kafka topic Rider_RideService publishes newly created rides on. */
    public static final String RIDE_CREATED_TOPIC = "ride-created";
    /** Suffix of the dead-letter topic paired with each consumed topic. */
    public static final String DLT_SUFFIX = ".DLT";
    public static final String RIDE_CREATED_DLT = RIDE_CREATED_TOPIC + DLT_SUFFIX;

    /** Consumer group of the ride-lifecycle listener. */
    public static final String RIDE_LIFECYCLE_GROUP_ID = "dispatch-ride-lifecycle-group";

    /** Inbox event-id prefixes used when a legacy message carries no eventId. */
    public static final String LEGACY_RIDE_CREATED_EVENT_PREFIX = "legacy:ride-created:";
    public static final String LEGACY_RIDE_LIFECYCLE_EVENT_PREFIX = "legacy:ride-lifecycle:";

    /** Optional field of a ride-lifecycle event: the ride's driver, when Rider_RideService knows it. */
    public static final String EVENT_FIELD_DRIVER_ID = "driverId";

    /** ShedLock name of the outbox drain job (a stored row name; do not change). */
    public static final String OUTBOX_DRAIN_LOCK_NAME = "dispatch-outbox-drain";
}
