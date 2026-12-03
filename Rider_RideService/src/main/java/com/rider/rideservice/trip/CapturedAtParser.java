package com.rider.rideservice.trip;

import com.rider.rideservice.time.LegacyZoneTime;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

/** Reads the {@code capturedAt} of a driver-app location fix (ISO-8601). Pure, no state. */
public final class CapturedAtParser {

    private CapturedAtParser() {
    }

    /**
     * @param text ISO-8601 date-time; with {@code Z} or an offset it is exact, zone-less text is read in {@code zone}
     *             (the business zone the apps' local timestamps are written in)
     * @return the instant, empty when the text is blank or not an ISO date-time (the fix is then not used)
     */
    public static Optional<Instant> parse(String text, ZoneId zone) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(LegacyZoneTime.parseDateTime(text, zone).atZone(zone).toInstant());
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }
}
