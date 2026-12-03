package com.railcab.searchsync.application.sync;

import java.time.Duration;
import java.time.Instant;

/** The rules for the incremental watermark. Pure. */
public final class WatermarkPolicy {

    private WatermarkPolicy() {
    }

    /** Where an incremental run starts reading: the stored watermark minus the overlap window. */
    public static Instant readFrom(Instant watermark, Duration overlap) {
        return watermark.minus(overlap);
    }

    /**
     * The watermark a successful run stores: the largest updated-at it read, but never later than the run's start (a row
     * dated in the future must not move the mark past "now").
     *
     * @return the new watermark, or null when the run read nothing with an updated-at (keep the old one)
     */
    public static Instant candidate(Instant maxSeen, Instant runStart) {
        if (maxSeen == null) {
            return null;
        }
        return maxSeen.isAfter(runStart) ? runStart : maxSeen;
    }

    /** How far behind "now" the watermark is. */
    public static Duration lag(Instant now, Instant watermark) {
        Duration lag = Duration.between(watermark, now);
        return lag.isNegative() ? Duration.ZERO : lag;
    }
}
