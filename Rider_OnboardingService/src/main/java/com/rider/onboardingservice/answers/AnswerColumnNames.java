package com.rider.onboardingservice.answers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Names of the answer tables and their columns. Pure functions, no database access.
 *
 * <p><b>The rule.</b> A field's column is its key, sanitised: camelCase becomes snake_case, everything is lower-cased, any
 * character other than {@code [a-z0-9_]} becomes {@code _}, and the result is cut to 63 characters (PostgreSQL's limit).
 * So {@code fullName} and {@code full_name} both give {@code full_name}. Then:
 * <ol>
 *   <li>A name the table uses itself ({@code submission_id}, {@code schema_version}, {@code updated_at}) gets the prefix
 *       {@code field_}: a key {@code updatedAt} is stored in {@code field_updated_at}.</li>
 *   <li>A key that already has a column keeps it. The store records the owning field key as the column's comment, so this
 *       holds across form versions even when a later version adds a key that sanitises to the same name.</li>
 *   <li>Any other clash (two keys of the form giving the same name, or a name already taken by another key's column) is
 *       settled in form order: the first key keeps the plain name, the next gets {@code _2}, then {@code _3} and so on (the
 *       name is shortened so the suffix still fits in 63 characters).</li>
 * </ol>
 * Identifiers built here contain only {@code [a-z0-9_]} and are always quoted by the store, so a key from an admin can
 * never change the SQL.
 */
public final class AnswerColumnNames {

    private AnswerColumnNames() {
    }

    /** {@code onboarding_answers_<sanitised type code>}, at most 63 characters. */
    public static String tableName(String typeCode) {
        return limit(AnswerStoreConstants.TABLE_PREFIX + sanitize(typeCode), AnswerStoreConstants.MAX_IDENTIFIER);
    }

    /** Lower-case letters, digits and underscores only (camelCase becomes snake_case). */
    public static String sanitize(String raw) {
        String snake = raw.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT);
        return snake.replaceAll("[^a-z0-9_]", "_");
    }

    /** The column a key gets when nothing else claims it: the sanitised key, {@code field_} first if it is reserved. */
    public static String preferredName(String fieldKey) {
        String name = sanitize(fieldKey);
        if (AnswerStoreConstants.RESERVED_COLUMNS.contains(name)) {
            name = AnswerStoreConstants.RESERVED_KEY_PREFIX + name;
        }
        return limit(name, AnswerStoreConstants.MAX_IDENTIFIER);
    }

    /** The column the earlier naming gave a key ({@code f_<sanitised key>}), used only for a legacy table. */
    public static String legacyName(String fieldKey) {
        return limit(AnswerStoreConstants.LEGACY_COLUMN_PREFIX + sanitize(fieldKey), AnswerStoreConstants.MAX_IDENTIFIER);
    }

    /**
     * Column of every key, in form order.
     *
     * @param keys            the form's field keys in form order (a repeated key counts once)
     * @param existingOwners  the table's existing columns: column name to the field key recorded on it, or {@code null}
     *                        when none is recorded (such a column is simply taken)
     * @return field key to column name
     */
    public static Map<String, String> resolve(List<String> keys, Map<String, String> existingOwners) {
        Map<String, String> columnByOwner = new HashMap<>();
        existingOwners.forEach((column, owner) -> {
            if (owner != null) {
                columnByOwner.merge(owner, column, (a, b) -> a.compareTo(b) <= 0 ? a : b);
            }
        });
        Set<String> taken = new HashSet<>(existingOwners.keySet());
        taken.addAll(AnswerStoreConstants.RESERVED_COLUMNS);

        Map<String, String> result = new LinkedHashMap<>();
        List<String> unassigned = new ArrayList<>();
        for (String key : new LinkedHashSet<>(keys)) {
            String own = columnByOwner.get(key);
            if (own != null) {
                result.put(key, own);
            } else {
                unassigned.add(key);
            }
        }
        for (String key : unassigned) {
            String name = free(preferredName(key), taken);
            taken.add(name);
            result.put(key, name);
        }
        // keep form order in the result
        Map<String, String> ordered = new LinkedHashMap<>();
        for (String key : new LinkedHashSet<>(keys)) {
            ordered.put(key, result.get(key));
        }
        return ordered;
    }

    /**
     * Column of every key for a legacy table ({@code f_<key>}), as the earlier naming had it: two keys giving the same
     * name share it, the first one written wins (that was the earlier behaviour, kept so old rows read the same).
     */
    public static Map<String, String> resolveLegacy(List<String> keys) {
        Map<String, String> result = new LinkedHashMap<>();
        Set<String> used = new HashSet<>();
        for (String key : new LinkedHashSet<>(keys)) {
            String name = legacyName(key);
            if (used.add(name)) {
                result.put(key, name);
            }
        }
        return result;
    }

    private static String free(String preferred, Set<String> taken) {
        if (!taken.contains(preferred)) {
            return preferred;
        }
        for (int n = 2; ; n++) {
            String suffix = "_" + n;
            String candidate = limit(preferred, AnswerStoreConstants.MAX_IDENTIFIER - suffix.length()) + suffix;
            if (!taken.contains(candidate)) {
                return candidate;
            }
        }
    }

    private static String limit(String identifier, int max) {
        return identifier.length() <= max ? identifier : identifier.substring(0, max);
    }
}
