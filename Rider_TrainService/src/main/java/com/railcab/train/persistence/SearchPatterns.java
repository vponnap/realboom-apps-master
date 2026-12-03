package com.railcab.train.persistence;

import java.util.List;
import java.util.Locale;

/** Helpers that normalise user-supplied search text and status lists before they reach a query. */
public final class SearchPatterns {

    /** The escape character used in the generated LIKE patterns. */
    public static final char ESCAPE = '\\';

    private SearchPatterns() {
    }

    /**
     * Builds a lower-case "contains" LIKE pattern, escaping the LIKE wildcards in the input.
     *
     * @param search the raw search text
     * @return {@code %text%} in lower case, or {@code null} when the input is null or blank
     */
    public static String contains(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        String escaped = search.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }

    /**
     * Upper-cases and de-duplicates status codes for case-insensitive comparison. A JPQL
     * {@code in ()} with an empty list is rejected by some databases, so an empty result is returned
     * as a single impossible placeholder.
     *
     * @param statuses raw status codes, may be null
     * @return a never-empty list of upper-case codes
     */
    public static List<String> upperNonEmpty(List<String> statuses) {
        if (statuses == null) {
            return List.of("");
        }
        List<String> out = statuses.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .toList();
        return out.isEmpty() ? List.of("") : out;
    }

    /**
     * Upper-cases a single status code.
     *
     * @param status raw status code
     * @return the trimmed upper-case code, or {@code null} for null
     */
    public static String upper(String status) {
        return status == null ? null : status.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * Tells whether a status list carries any real value.
     *
     * @param statuses raw status codes, may be null
     * @return true when at least one non-blank code is present
     */
    public static boolean hasAny(List<String> statuses) {
        return statuses != null && statuses.stream().anyMatch(s -> s != null && !s.isBlank());
    }
}
