package com.railcab.searchsync.domain.rules;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.Date;
import java.util.Map;

/** Pure conversions between the loosely typed values sources return and what the slots need. */
public final class Values {

    private Values() {
    }

    /** Reads a (possibly nested, dot-separated) field of a record's values; null when any part is absent. */
    public static Object path(Map<String, Object> values, String path) {
        if (values == null || path == null) {
            return null;
        }
        if (values.containsKey(path)) {
            return values.get(path);
        }
        Object current = values;
        for (String part : path.split("\\.")) {
            if (current instanceof Map<?, ?> map) {
                current = map.get(part);
            } else {
                return null;
            }
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    /** Text form of a value as the owning services would produce it ({@code String.valueOf}, but plain decimals). */
    public static String asText(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String s) {
            return s;
        }
        if (value instanceof BigDecimal bd) {
            return bd.toPlainString();
        }
        if (isTemporal(value)) {
            return toInstant(value, ZoneId.of("UTC")).toString();
        }
        return String.valueOf(value);
    }

    /** The text of a key, used in document ids. */
    public static String keyText(Object key) {
        return asText(key);
    }

    /** Converts a date-like value to an instant; zone-less values are read in {@code zone}. */
    public static Instant toInstant(Object value, ZoneId zone) {
        if (value == null) {
            return null;
        }
        if (value instanceof Instant i) {
            return i;
        }
        if (value instanceof Timestamp ts) {
            return ts.toInstant();
        }
        if (value instanceof Date d) {
            return Instant.ofEpochMilli(d.getTime());
        }
        if (value instanceof LocalDateTime ldt) {
            return ldt.atZone(zone).toInstant();
        }
        if (value instanceof LocalDate ld) {
            return ld.atStartOfDay(zone).toInstant();
        }
        if (value instanceof OffsetDateTime odt) {
            return odt.toInstant();
        }
        if (value instanceof ZonedDateTime zdt) {
            return zdt.toInstant();
        }
        if (value instanceof Number n) {
            return Instant.ofEpochMilli(n.longValue());
        }
        String text = String.valueOf(value).trim();
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException ignored) {
            // fall through to the zone-less and offset forms
        }
        try {
            return OffsetDateTime.parse(text).toInstant();
        } catch (DateTimeParseException ignored) {
            // fall through
        }
        try {
            return LocalDateTime.parse(text).atZone(zone).toInstant();
        } catch (DateTimeParseException ignored) {
            // fall through
        }
        try {
            return LocalDate.parse(text).atStartOfDay(zone).toInstant();
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("not a date: " + text, e);
        }
    }

    /** A calendar date: a date value read in {@code zone}, or the date part of an instant in that zone. */
    public static LocalDate toLocalDate(Object value, ZoneId zone) {
        if (value instanceof LocalDate ld) {
            return ld;
        }
        if (value instanceof java.sql.Date sd) {
            return sd.toLocalDate();
        }
        return toInstant(value, zone).atZone(zone).toLocalDate();
    }

    /** Whether the value is a date-like type that {@link #toInstant} converts without parsing. */
    public static boolean isTemporal(Object value) {
        return value instanceof Instant || value instanceof Date || value instanceof LocalDateTime
                || value instanceof LocalDate || value instanceof OffsetDateTime || value instanceof ZonedDateTime;
    }

    /** True for a null, an empty or blank string, or an empty collection. */
    public static boolean isBlank(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof CharSequence cs) {
            return cs.toString().isBlank();
        }
        return value instanceof Collection<?> c && c.isEmpty();
    }
}
