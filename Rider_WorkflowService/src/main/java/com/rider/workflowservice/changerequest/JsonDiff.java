package com.rider.workflowservice.changerequest;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Field-level difference between two JSON documents, for a checker to read the previous and the proposed value side
 * by side.
 *
 * <ul>
 *   <li>Objects are compared key by key (keys in sorted order), arrays element by element by index; a
 *       whole object or array that exists on one side only is reported once, as one ADDED or REMOVED entry at its path.</li>
 *   <li>A path uses dots for keys and brackets for indexes ({@code fees.payment[2].pct}); a key that is not a plain
 *       identifier is written {@code ["odd.key"]}. The root is {@value #ROOT}.</li>
 *   <li>A key that is missing is different from a key that is null: {@code {"a":null}} against {@code {}} is a
 *       REMOVED entry whose before is {@code null} (JSON null).</li>
 *   <li>Numbers are compared by value ({@code 1} equals {@code 1.0}); a value that changes type (text "1" to number 1,
 *       object to array, scalar to object) is one CHANGED entry holding both whole values.</li>
 *   <li>The entries come out in a fixed order (depth first, keys sorted, indexes ascending), so the same two documents
 *       always give the same list.</li>
 * </ul>
 */
public final class JsonDiff {

    /** The path of the document itself, used when the two documents differ at the top level. */
    public static final String ROOT = "$";

    private static final Pattern PLAIN_KEY = Pattern.compile("[A-Za-z_][A-Za-z0-9_-]*");

    private JsonDiff() {
    }

    /** What happened to a path. */
    public enum Change { ADDED, REMOVED, CHANGED }

    /**
     * One difference. {@code before} is null for ADDED and {@code after} is null for REMOVED (a JSON null value is a
     * {@code NullNode}, not a Java null).
     */
    public record Entry(String path, Change change, JsonNode before, JsonNode after) {
    }

    /** All differences, plus how many of each kind. */
    public record Result(List<Entry> entries, int added, int removed, int changed) {
    }

    /**
     * Compares two documents.
     *
     * @param before the previous value (null counts as JSON null)
     * @param after  the proposed value (null counts as JSON null)
     * @return the differences; empty when the documents are equal
     */
    public static Result diff(JsonNode before, JsonNode after) {
        List<Entry> entries = new ArrayList<>();
        compare(ROOT, before, after, entries);
        int added = 0;
        int removed = 0;
        int changed = 0;
        for (Entry entry : entries) {
            switch (entry.change()) {
                case ADDED -> added++;
                case REMOVED -> removed++;
                case CHANGED -> changed++;
            }
        }
        return new Result(List.copyOf(entries), added, removed, changed);
    }

    private static void compare(String path, JsonNode before, JsonNode after, List<Entry> out) {
        if (before != null && after != null && before.isObject() && after.isObject()) {
            TreeSet<String> keys = new TreeSet<>();
            before.fieldNames().forEachRemaining(keys::add);
            after.fieldNames().forEachRemaining(keys::add);
            for (String key : keys) {
                String child = ROOT.equals(path) ? keyPath("", key, true) : keyPath(path, key, false);
                presenceCompare(child, before.has(key) ? before.get(key) : null, after.has(key) ? after.get(key) : null, out);
            }
        } else if (before != null && after != null && before.isArray() && after.isArray()) {
            int longest = Math.max(before.size(), after.size());
            for (int i = 0; i < longest; i++) {
                presenceCompare(path + "[" + i + "]", i < before.size() ? before.get(i) : null,
                        i < after.size() ? after.get(i) : null, out);
            }
        } else if (!sameScalar(before, after)) {
            out.add(new Entry(path, Change.CHANGED, before, after));
        }
    }

    /** Compares one slot that may exist on only one side (a key or an index). */
    private static void presenceCompare(String path, JsonNode before, JsonNode after, List<Entry> out) {
        if (before == null && after == null) {
            return;
        }
        if (before == null) {
            out.add(new Entry(path, Change.ADDED, null, after));
        } else if (after == null) {
            out.add(new Entry(path, Change.REMOVED, before, null));
        } else {
            compare(path, before, after, out);
        }
    }

    /** Equal scalars; numbers by value. Anything that is not a pair of equal scalars is "different". */
    private static boolean sameScalar(JsonNode a, JsonNode b) {
        if (a == null || b == null) {
            return a == b;
        }
        if (a.isContainerNode() || b.isContainerNode()) {
            return false;
        }
        if (a.isNumber() && b.isNumber()) {
            return a.decimalValue().compareTo(b.decimalValue()) == 0;
        }
        return a.equals(b);
    }

    private static String keyPath(String parent, String key, boolean top) {
        if (PLAIN_KEY.matcher(key).matches()) {
            return top || parent.isEmpty() ? key : parent + "." + key;
        }
        return parent + "[\"" + key.replace("\\", "\\\\").replace("\"", "\\\"") + "\"]";
    }
}
