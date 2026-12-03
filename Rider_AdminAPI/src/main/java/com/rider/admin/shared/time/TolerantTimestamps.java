package com.rider.admin.shared.time;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.List;

/**
 * Reads timestamps that other services send, in whatever shape they use today or may use tomorrow, without ever
 * throwing. Pure functions, no state.
 *
 * <p>Accepted: ISO with {@code Z} or an offset (an instant, the source zone is ignored), zone-less ISO date-time or
 * {@code yyyy-MM-dd HH:mm:ss} (read in the source zone), date-only {@code yyyy-MM-dd} (start of that day in the source
 * zone), epoch seconds or milliseconds (number or digit-only text), the Java array form
 * {@code [2026,10,20,10,0,0,nanos]} (zone-less), and the Java time / {@link Date} types. Null, blank and garbage give
 * {@code null}.
 */
public final class TolerantTimestamps {

    private TolerantTimestamps() {
    }

    /** The instant a value stands for, or null when it is empty or not a timestamp. */
    public static Instant toInstant(Object value, ZoneId sourceZone) {
        if (value == null) {
            return null;
        }
        try {
            return convert(value, sourceZone);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Like {@link #toInstant} but returns {@code fallback} instead of null. */
    public static Instant toInstantOrElse(Object value, ZoneId sourceZone, Instant fallback) {
        Instant instant = toInstant(value, sourceZone);
        return instant == null ? fallback : instant;
    }

    /**
     * The wall-clock reading of a value in the legacy zone, or null. A zone-less value read in the same zone it is
     * shown in is returned untouched (no daylight-saving normalisation); an instant is converted to the legacy zone.
     */
    public static LocalDateTime toLegacyLocalDateTime(Object value, ZoneId sourceZone, ZoneId legacyZone) {
        if (value == null) {
            return null;
        }
        try {
            if (value instanceof LocalDateTime local && sourceZone.equals(legacyZone)) {
                return local;
            }
            LocalDateTime zoneLess = zoneLess(value);
            if (zoneLess != null && sourceZone.equals(legacyZone)) {
                return zoneLess;
            }
            Instant instant = convert(value, sourceZone);
            return instant == null ? null : LocalDateTime.ofInstant(instant, legacyZone);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static Instant convert(Object value, ZoneId sourceZone) {
        if (value instanceof Instant instant) {
            return instant;
        }
        if (value instanceof Date date) {
            return date.toInstant();
        }
        if (value instanceof OffsetDateTime offset) {
            return offset.toInstant();
        }
        if (value instanceof ZonedDateTime zoned) {
            return zoned.toInstant();
        }
        if (value instanceof LocalDateTime local) {
            return local.atZone(sourceZone).toInstant();
        }
        if (value instanceof LocalDate day) {
            return day.atStartOfDay(sourceZone).toInstant();
        }
        if (value instanceof Number number) {
            return epoch(number);
        }
        if (value instanceof CharSequence text) {
            return fromText(text.toString().trim(), sourceZone);
        }
        LocalDateTime parts = fromParts(value);
        return parts == null ? null : parts.atZone(sourceZone).toInstant();
    }

    /** The zone-less reading of a text or array value, null when the value carries a zone or is not zone-less. */
    private static LocalDateTime zoneLess(Object value) {
        if (value instanceof CharSequence text) {
            return zoneLessText(text.toString().trim());
        }
        if (value instanceof Instant || value instanceof Date || value instanceof OffsetDateTime
                || value instanceof ZonedDateTime || value instanceof Number || value instanceof LocalDate) {
            return null;
        }
        return fromParts(value);
    }

    private static LocalDateTime zoneLessText(String text) {
        if (text.isEmpty()) {
            return null;
        }
        try {
            return LocalDateTime.parse(isoSeparator(text));
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static Instant fromText(String text, ZoneId sourceZone) {
        if (text.isEmpty()) {
            return null;
        }
        LocalDateTime local = zoneLessText(text);
        if (local != null) {
            return local.atZone(sourceZone).toInstant();
        }
        try {
            return ZonedDateTime.parse(isoSeparator(text)).toInstant();
        } catch (DateTimeException ignored) {
            // not an offset form, try the next shape
        }
        if (text.length() == TimeConstants.DATE_ONLY_LENGTH && !digitsOnly(text)) {
            try {
                return LocalDate.parse(text).atStartOfDay(sourceZone).toInstant();
            } catch (DateTimeException ignored) {
                return null;
            }
        }
        if (digitsOnly(text)) {
            return epochText(text);
        }
        return null;
    }

    /** Accepts the SQL style "yyyy-MM-dd HH:mm:ss" by reading the space as the ISO "T". */
    private static String isoSeparator(String text) {
        if (text.length() > TimeConstants.DATE_TIME_SEPARATOR_INDEX
                && text.charAt(TimeConstants.DATE_TIME_SEPARATOR_INDEX) == ' ') {
            return text.substring(0, TimeConstants.DATE_TIME_SEPARATOR_INDEX) + 'T'
                    + text.substring(TimeConstants.DATE_TIME_SEPARATOR_INDEX + 1);
        }
        return text;
    }

    private static Instant epochText(String digits) {
        if (digits.length() == TimeConstants.EPOCH_SECONDS_DIGITS) {
            return Instant.ofEpochSecond(Long.parseLong(digits));
        }
        if (digits.length() == TimeConstants.EPOCH_MILLIS_DIGITS) {
            return Instant.ofEpochMilli(Long.parseLong(digits));
        }
        return null;
    }

    private static Instant epoch(Number number) {
        double asDouble = number.doubleValue();
        if (Double.isNaN(asDouble) || Double.isInfinite(asDouble)) {
            return null;
        }
        long whole = number.longValue();
        if (Math.abs(whole) < TimeConstants.EPOCH_SECONDS_LIMIT) {
            return Instant.ofEpochSecond(whole);
        }
        return Instant.ofEpochMilli(whole);
    }

    private static boolean digitsOnly(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (!Character.isDigit(text.charAt(i))) {
                return false;
            }
        }
        return !text.isEmpty();
    }

    /** The array form {@code [year, month, day, hour?, minute?, second?, nano?]} as a list or int array. */
    private static LocalDateTime fromParts(Object value) {
        long[] parts = partsOf(value);
        if (parts == null || parts.length < TimeConstants.ARRAY_MIN_PARTS) {
            return null;
        }
        return LocalDateTime.of((int) parts[0], (int) parts[1], (int) parts[2],
                at(parts, TimeConstants.ARRAY_HOUR), at(parts, TimeConstants.ARRAY_MINUTE), at(parts, TimeConstants.ARRAY_SECOND), at(parts, TimeConstants.ARRAY_NANO));
    }

    private static int at(long[] parts, int index) {
        return index < parts.length ? (int) parts[index] : 0;
    }

    private static long[] partsOf(Object value) {
        if (value instanceof int[] ints) {
            long[] result = new long[ints.length];
            for (int i = 0; i < ints.length; i++) {
                result[i] = ints[i];
            }
            return result;
        }
        if (value instanceof long[] longs) {
            return longs;
        }
        if (value instanceof List<?> list) {
            long[] result = new long[list.size()];
            for (int i = 0; i < result.length; i++) {
                if (!(list.get(i) instanceof Number number)) {
                    return null;
                }
                result[i] = number.longValue();
            }
            return result;
        }
        return null;
    }
}
