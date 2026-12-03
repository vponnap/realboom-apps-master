package com.railcab.config.qa.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Finds the catalog endpoint a call belongs to. A pattern segment {@code {x}} matches exactly one segment, a last
 * segment {@code **} matches the rest of the path (nothing included), anything else must be equal. The method must be the
 * method of the row. Several patterns can match: the most specific wins (most fixed segments, then a pattern without
 * {@code **}, then the longer one), so a specific entry always beats a wildcard entry. A wildcard entry with fewer than
 * {@link QaConstants#MIN_FIXED_SEGMENTS_BEFORE_REST} fixed segments (the legacy {@code /api/v1/**}) is never used for matching.
 */
public final class QaEndpointMatcher {

    private static final String REST = "**";

    private record Candidate(QaEndpoint endpoint, List<String> segments, int fixed, boolean rest) {
    }

    private static final Comparator<Candidate> MOST_SPECIFIC = Comparator.comparingInt(Candidate::fixed).reversed()
            .thenComparing(Candidate::rest).thenComparing(c -> -c.segments().size())
            .thenComparing(c -> c.endpoint().path());

    private final Map<String, List<Candidate>> byMethod = new HashMap<>();

    /**
     * Builds a matcher over the catalog rows.
     *
     * @param rows the stored rows; the ones that are not documented are ignored
     */
    public QaEndpointMatcher(List<QaEndpoint> rows) {
        for (QaEndpoint e : rows) {
            if (!e.documented()) {
                continue;
            }
            List<String> segments = QaEndpointPaths.segments(e.path());
            int fixed = (int) segments.stream().filter(s -> !isPlaceholder(s) && !REST.equals(s)).count();
            boolean rest = segments.contains(REST);
            if (rest && fixed < QaConstants.MIN_FIXED_SEGMENTS_BEFORE_REST) {
                continue;   // too broad to say which endpoint a call is (for example the legacy GET /api/v1/**)
            }
            byMethod.computeIfAbsent(e.method(), k -> new ArrayList<>()).add(new Candidate(e, segments, fixed, rest));
        }
        byMethod.values().forEach(list -> list.sort(MOST_SPECIFIC));
    }

    /**
     * The endpoint of a call.
     *
     * @param method the HTTP method of the call
     * @param path   the normalised path of the call
     * @return the most specific matching catalog row, or empty when the call matches nothing (an undocumented endpoint)
     */
    public Optional<QaEndpoint> find(String method, String path) {
        List<String> call = QaEndpointPaths.segments(path);
        for (Candidate c : byMethod.getOrDefault(method, List.of())) {
            if (matches(c.segments(), call)) {
                return Optional.of(c.endpoint());
            }
        }
        return Optional.empty();
    }

    static boolean matches(List<String> pattern, List<String> call) {
        for (int i = 0; i < pattern.size(); i++) {
            String p = pattern.get(i);
            if (REST.equals(p)) {
                return true;
            }
            if (i >= call.size()) {
                return false;
            }
            if (!isPlaceholder(p) && !p.equals(call.get(i))) {
                return false;
            }
        }
        return pattern.size() == call.size();
    }

    private static boolean isPlaceholder(String segment) {
        return segment.startsWith("{") && segment.endsWith("}");
    }
}
