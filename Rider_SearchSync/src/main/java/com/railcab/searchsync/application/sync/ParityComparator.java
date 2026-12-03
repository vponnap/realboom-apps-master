package com.railcab.searchsync.application.sync;

import com.railcab.searchsync.domain.document.SearchDocument;
import com.railcab.searchsync.domain.document.SearchSlots;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Compares the document a sync would write with what the index holds (the JSON source Rider_SearchAPI would read back),
 * over the slots the job maps. {@code updatedAt} and an unmapped {@code createdAt} are ignored: the event path sets them to
 * "now", so they differ by design.
 */
public final class ParityComparator {

    private ParityComparator() {
    }

    /** The differences, one readable line each; empty when the document matches. */
    public static List<String> differences(SearchDocument expected, Map<String, Object> stored, Collection<String> mappedSlots) {
        List<String> differences = new ArrayList<>();
        for (String slot : mappedSlots) {
            Object want = valueOf(expected, slot);
            Object have = stored.get(slot);
            if (!same(slot, want, have)) {
                differences.add(slot + ": expected " + want + " but index has " + have);
            }
        }
        return differences;
    }

    private static Object valueOf(SearchDocument document, String slot) {
        if (SearchSlots.OWNER_KEY.equals(slot)) {
            return document.ownerKey();
        }
        if (SearchSlots.CREATED_AT.equals(slot)) {
            return document.createdAt();
        }
        return document.slots().get(slot);
    }

    private static boolean same(String slot, Object want, Object have) {
        if (want == null || have == null) {
            return want == null && have == null;
        }
        if (want instanceof Instant instant) {
            try {
                return instant.equals(Instant.parse(String.valueOf(have)));
            } catch (DateTimeParseException e) {
                return false;
            }
        }
        if (want instanceof Number number && have instanceof Number other) {
            return Double.compare(number.doubleValue(), other.doubleValue()) == 0;
        }
        return Objects.equals(String.valueOf(want), String.valueOf(have));
    }
}
