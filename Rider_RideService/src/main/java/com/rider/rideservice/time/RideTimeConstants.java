package com.rider.rideservice.time;

import java.time.LocalTime;

/** Fixed values for the legacy-zone time handling in the ride service. */
public final class RideTimeConstants {

    /** Property prefix: {@code railcab.time.legacy-zone} (env {@code RAILCAB_TIME_LEGACY_ZONE}). */
    public static final String PROPERTY_PREFIX = "railcab.time";

    /** The zone every stored zone-less ride timestamp is written in today (apps and JVM are IST). */
    public static final String DEFAULT_LEGACY_ZONE = "Asia/Kolkata";

    /** Key under which the legacy zone is offered to Jackson deserializers (InjectableValues). */
    public static final String LEGACY_ZONE_INJECTABLE_KEY = "railcab.time.legacyZone";

    /**
     * Last representable instant of a day that survives a round trip through a Postgres
     * {@code timestamp} (microsecond precision): nanoseconds above micros would round into the next day.
     */
    public static final LocalTime END_OF_DAY = LocalTime.of(23, 59, 59, 999_999_000);

    private RideTimeConstants() {
    }
}
