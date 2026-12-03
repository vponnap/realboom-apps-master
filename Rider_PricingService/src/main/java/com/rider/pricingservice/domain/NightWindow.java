package com.rider.pricingservice.domain;

import java.time.LocalTime;

/**
 * Whether a local time falls in the night-charge window. The window starts at {@code start} (inclusive) and ends at
 * {@code end} (exclusive); when {@code start} is after {@code end} it wraps midnight (22:00-06:00). Equal bounds mean
 * no night window.
 */
public final class NightWindow {

    private NightWindow() {
    }

    /** True when {@code now} lies in [start, end), wrapping midnight when start &gt; end. */
    public static boolean contains(LocalTime now, LocalTime start, LocalTime end) {
        if (now == null || start == null || end == null || start.equals(end)) {
            return false;
        }
        if (start.isBefore(end)) {
            return !now.isBefore(start) && now.isBefore(end);
        }
        return !now.isBefore(start) || now.isBefore(end);
    }
}
