package com.rider.rideservice.time;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAccessor;

/**
 * Pure conversions between what a client may send and the zone-less wall-clock values stored in the
 * ride tables (written in the legacy business zone). No state, no business rules.
 */
public final class LegacyZoneTime {

    private LegacyZoneTime() {
    }

    /** The current wall-clock time in {@code zone}, derived from the injected clock's instant. */
    public static LocalDateTime now(Instant instant, ZoneId zone) {
        return LocalDateTime.ofInstant(instant, zone);
    }

    /**
     * Parses an ISO date-time. Zone-less text is returned as written (it is already legacy-zone
     * wall-clock); text with {@code Z} or an offset is converted to the zone's wall-clock.
     *
     * @throws DateTimeException if the text is not an ISO date-time
     */
    public static LocalDateTime parseDateTime(String text, ZoneId zone) {
        TemporalAccessor parsed = DateTimeFormatter.ISO_DATE_TIME.parseBest(
                text.trim(), ZonedDateTime::from, LocalDateTime::from);
        if (parsed instanceof ZonedDateTime zoned) {
            return zoned.withZoneSameInstant(zone).toLocalDateTime();
        }
        return (LocalDateTime) parsed;
    }

    /**
     * Resolves one bound of an admin from/to window to the zone-less value compared with the stored
     * columns. A date-only value ({@code yyyy-MM-dd}) means the whole legacy-zone day: its first
     * moment as a lower bound, its last representable moment as an upper bound.
     *
     * @throws DateTimeException if the text is neither an ISO date nor an ISO date-time
     */
    public static LocalDateTime windowBound(String text, boolean upperBound, ZoneId zone) {
        String value = text.trim();
        if (value.length() == 10) {
            LocalDate day = LocalDate.parse(value);
            return upperBound ? day.atTime(RideTimeConstants.END_OF_DAY) : day.atStartOfDay();
        }
        return parseDateTime(value, zone);
    }
}
