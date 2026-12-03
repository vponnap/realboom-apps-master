package com.railcab.config.qa.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Folds the calls of one recorded run into the endpoint inventory. Pure: it takes the stored rows and returns the rows
 * to save. Every call is matched to the catalog ({@link QaEndpointMatcher}); a call that matches nothing becomes (or
 * updates) an undocumented row under its normalised path. A scenario counts once per endpoint however many calls it made.
 */
public final class QaEndpointAggregator {

    private QaEndpointAggregator() {
    }

    /**
     * The calls of one scenario execution.
     *
     * @param testKey the test case that made them
     * @param hits    the calls, as reported
     */
    public record ScenarioHits(String testKey, List<QaEndpointHit> hits) {
    }

    private static final class Acc {
        long scenarios;
        long calls;
        final Set<String> testKeys = new LinkedHashSet<>();
    }

    /**
     * Applies a run.
     *
     * @param runId          the run
     * @param runStartedAt   when it started
     * @param scenarios      the scenarios that made calls
     * @param existing       every stored row (documented or not)
     * @param ids            source of new ids
     * @param now            time of the update
     * @return the rows to insert or replace; empty when no scenario made a call
     */
    public static List<QaEndpoint> apply(String runId, Instant runStartedAt, List<ScenarioHits> scenarios,
                                         List<QaEndpoint> existing, Supplier<String> ids, Instant now) {
        QaEndpointMatcher matcher = new QaEndpointMatcher(existing);
        Map<String, QaEndpoint> byKey = new LinkedHashMap<>();
        existing.forEach(e -> byKey.put(e.key(), e));
        Map<String, Acc> totals = new LinkedHashMap<>();
        Map<String, QaEndpoint> created = new LinkedHashMap<>();
        for (ScenarioHits scenario : scenarios) {
            Map<String, Long> perScenario = new LinkedHashMap<>();
            for (QaEndpointHit hit : scenario.hits()) {
                String method = hit.method().toUpperCase(Locale.ROOT);
                String path = QaEndpointPaths.normalize(hit.path());
                String key = matcher.find(method, path).map(QaEndpoint::key).orElseGet(() -> QaEndpoint.key(method, path));
                if (!byKey.containsKey(key) && !created.containsKey(key)) {
                    created.put(key, undocumented(ids.get(), method, path, now));
                }
                perScenario.merge(key, hit.count() == null ? 1L : hit.count(), Long::sum);
            }
            perScenario.forEach((key, calls) -> {
                Acc acc = totals.computeIfAbsent(key, k -> new Acc());
                acc.scenarios++;
                acc.calls += calls;
                acc.testKeys.add(scenario.testKey());
            });
        }
        List<QaEndpoint> out = new ArrayList<>();
        totals.forEach((key, acc) -> {
            QaEndpoint row = byKey.containsKey(key) ? byKey.get(key) : created.get(key);
            out.add(row.withHits(acc.scenarios, acc.calls, runStartedAt, runId, List.copyOf(acc.testKeys)));
        });
        return out;
    }

    private static QaEndpoint undocumented(String id, String method, String path, Instant now) {
        return new QaEndpoint(id, method, path, null, null, null, QaConstants.UNDOCUMENTED_MODULE, serviceSegment(path), null,
                null, false, 0, 0, null, null, List.of(), now, null);
    }

    /** The part after {@code /api/v1/} (for example {@code config}), else the first segment, else {@code unknown}. */
    static String serviceSegment(String path) {
        List<String> segments = QaEndpointPaths.segments(path);
        int at = segments.size() > 2 && "api".equals(segments.get(0)) ? 2 : 0;
        return segments.size() > at ? segments.get(at) : QaConstants.UNKNOWN_SUB_MODULE;
    }
}
