package com.rider.locationservice.location.heartbeat;

import java.util.List;
import java.util.OptionalLong;

/** Tracks when each driver last pinged, so silent drivers can be found cheaply. */
public interface DriverHeartbeatRepository {

    /** Records a ping received at {@code epochMs} (server time). */
    void touch(String driverId, long epochMs);

    /** Last ping time of the driver, if tracked. */
    OptionalLong lastSeen(String driverId);

    /** Ids of drivers whose last ping is at or before {@code cutoffMs}, oldest first, at most {@code limit}. */
    List<String> findSilentSince(long cutoffMs, int limit);

    /** Stops tracking the driver. */
    void remove(String driverId);
}
