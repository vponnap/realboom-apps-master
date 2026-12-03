package com.rider.rideservice.location;

import java.time.Duration;

/** Fixed values of the per-ride last-location cache written by the driver-location relay. */
public final class LastLocationConstants {

    /** Redis key of a ride's last relayed position: {@code ride:lastloc:{rideId}}. */
    public static final String KEY_PREFIX = "ride:lastloc:";

    /** How long a relayed position stays usable without a newer ping. */
    public static final Duration TTL = Duration.ofSeconds(120);

    private LastLocationConstants() {
    }
}
