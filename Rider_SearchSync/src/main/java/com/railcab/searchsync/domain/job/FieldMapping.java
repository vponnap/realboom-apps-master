package com.railcab.searchsync.domain.job;

import com.railcab.searchsync.domain.error.InvalidJobException;
import java.util.List;
import java.util.Map;

/**
 * One search slot filled from one or more source fields.
 *
 * @param to           the target slot ({@code text1..15, amount1..5, number1..5, date1..5, datetime1..5, createdAt})
 * @param from         source field names (nested Mongo paths use dots); may be empty for {@link Transform#CONSTANT}
 * @param transform    the transform applied to the source values
 * @param separator    CONCAT/JOIN separator (null = none for CONCAT, comma for JOIN)
 * @param zone         zone id used to read zone-less dates (default UTC)
 * @param keep         MASK: characters kept at the end
 * @param custom       CUSTOM: the name of the registered transformer
 * @param lookup       LOOKUP: source value (as text) to slot value, for example an ordinal column to its enum name
 * @param defaultValue used when the result is null or blank
 */
public record FieldMapping(String to, List<String> from, Transform transform, String separator, String zone, int keep,
                           String custom, Map<String, String> lookup, String defaultValue) {

    public FieldMapping {
        if (to == null || to.isBlank()) {
            throw new InvalidJobException("a field mapping needs a target slot ('to')");
        }
        from = from == null ? List.of() : List.copyOf(from);
        lookup = lookup == null ? Map.of() : Map.copyOf(lookup);
        transform = transform == null ? Transform.COPY : transform;
        if (keep < 0) {
            throw new InvalidJobException("mapping " + to + ": keep must not be negative");
        }
    }

    /** A mapping without a lookup table. */
    public FieldMapping(String to, List<String> from, Transform transform, String separator, String zone, int keep,
                        String custom, String defaultValue) {
        this(to, from, transform, separator, zone, keep, custom, null, defaultValue);
    }

    /** A plain copy of one source field into a slot. */
    public static FieldMapping copy(String to, String from) {
        return new FieldMapping(to, List.of(from), Transform.COPY, null, null, 0, null, null, null);
    }

    /** A mapping with a transform and the given source fields. */
    public static FieldMapping of(String to, Transform transform, String... from) {
        return new FieldMapping(to, List.of(from), transform, null, null, 0, null, null, null);
    }
}
