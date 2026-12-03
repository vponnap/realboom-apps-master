package com.rider.locationservice.location;

import java.time.Duration;

/** Fixed values of the driver-location feature. */
public final class LocationConstants {

    /**
     * Lifetime of a driver's last-known-position hash; matches the H3 cell TTL, past which a position is
     * stale/unknown rather than cached forever.
     */
    public static final Duration LAST_KNOWN_TTL = Duration.ofHours(24);

    /** Ping outcome reasons returned to the driver app. */
    public static final String REASON_SMOOTHED = "GPS_NOISE_FILTER_SMOOTHED_PING";
    public static final String REASON_ACCEPTED_RAW = "ACCEPTED_RAW";

    /** Classpath location of the Lua script that stores one ping in a single round trip. */
    public static final String PING_SCRIPT_PATH = "redis/driver-ping.lua";

    /** Script flags: move the filter anchor, or leave it; and the empty organization. */
    public static final String SCRIPT_TRUE = "1";
    public static final String SCRIPT_FALSE = "0";
    public static final String SCRIPT_NO_TENANT = "";

    /** Dispatch internal endpoint (relative to {@code <dispatch>/api/v1}) that marks a stale driver offline. */
    public static final String DISPATCH_STALE_OFFLINE_PATH = "/internal/drivers/{driverId}/stale-offline";

    private LocationConstants() {
    }
}
