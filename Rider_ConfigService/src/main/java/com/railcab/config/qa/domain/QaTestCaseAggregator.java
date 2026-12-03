package com.railcab.config.qa.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Folds the scenarios of one recorded run into the test case aggregates. Pure: it takes the stored aggregates and
 * returns the ones to save.
 *
 * <p>Rules: a test case that appears more than once in a run (an outline with several examples) counts once, FAILED if
 * any example failed. A new run adds one to the run count and to the count of its status, and replaces the "latest"
 * fields unless it started before the run the aggregate already shows (a late upload of an old run). A repeat upload
 * of the same build (a replacement) never adds to the run count: it corrects the aggregates that still show that run
 * and leaves the ones a later run has taken over.
 */
public final class QaTestCaseAggregator {

    private QaTestCaseAggregator() {
    }

    /** One test case as it came out of one run. */
    private record Outcome(String name, String tcId, String app, String module, String subModule, Set<String> suites,
                           String status, long durationMs, String failureMessage, List<QaEvidence> evidence) {
    }

    /**
     * Applies a run.
     *
     * @param run         the run as stored (its id, release, start, environment and workspace are used)
     * @param scenarios   the run's scenarios with their keys filled in
     * @param replacement true when a run of the same build and workspace was already recorded
     * @param existing    the stored aggregates of this workspace and environment, by test key
     * @param ids         source of new ids
     * @return the aggregates to insert or replace
     */
    public static List<QaTestCase> apply(QaRunSummary run, List<QaScenario> scenarios, boolean replacement,
                                         Map<String, QaTestCase> existing, Supplier<String> ids) {
        List<QaTestCase> out = new ArrayList<>();
        for (Map.Entry<String, Outcome> entry : outcomes(scenarios).entrySet()) {
            QaTestCase current = existing.get(entry.getKey());
            QaTestCase next = current == null ? created(run, entry.getKey(), entry.getValue(), ids.get())
                    : replacement ? corrected(run, current, entry.getValue()) : added(run, current, entry.getValue());
            if (next != null) {
                out.add(next);
            }
        }
        return out;
    }

    private static Map<String, Outcome> outcomes(List<QaScenario> scenarios) {
        Map<String, Outcome> byKey = new LinkedHashMap<>();
        for (QaScenario s : scenarios) {
            Outcome previous = byKey.get(s.testKey());
            Set<String> suites = new LinkedHashSet<>(QaSuites.ofScenario(s.tags()));
            if (previous == null) {
                byKey.put(s.testKey(), new Outcome(s.name(), s.tcId(), s.app(), s.module(), s.subModule(), suites,
                        s.status(), s.durationMs(), QaConstants.STATUS_FAILED.equals(s.status()) ? s.failureMessage() : null,
                        s.evidence()));
            } else {
                previous.suites().addAll(suites);
                String status = worst(previous.status(), s.status());
                String message = previous.failureMessage() != null ? previous.failureMessage()
                        : QaConstants.STATUS_FAILED.equals(s.status()) ? s.failureMessage() : null;
                byKey.put(s.testKey(), new Outcome(previous.name(), previous.tcId() != null ? previous.tcId() : s.tcId(),
                        previous.app(), previous.module(), previous.subModule(), previous.suites(), status,
                        previous.durationMs() + s.durationMs(), message, evidenceOf(previous, s)));
            }
        }
        return byKey;
    }

    /** The screenshots of the first example, unless a later example failed and has its own: then the failure wins. */
    private static List<QaEvidence> evidenceOf(Outcome previous, QaScenario next) {
        boolean nextFailed = QaConstants.STATUS_FAILED.equals(next.status());
        boolean previousFailed = QaConstants.STATUS_FAILED.equals(previous.status());
        if (previous.evidence().isEmpty() || (nextFailed && !previousFailed && !next.evidence().isEmpty())) {
            return next.evidence().isEmpty() ? previous.evidence() : next.evidence();
        }
        return previous.evidence();
    }

    private static String worst(String a, String b) {
        if (QaConstants.STATUS_FAILED.equals(a) || QaConstants.STATUS_FAILED.equals(b)) {
            return QaConstants.STATUS_FAILED;
        }
        return QaConstants.STATUS_PASSED.equals(a) || QaConstants.STATUS_PASSED.equals(b)
                ? QaConstants.STATUS_PASSED : QaConstants.STATUS_SKIPPED;
    }

    private static QaTestCase created(QaRunSummary run, String key, Outcome o, String id) {
        return new QaTestCase(id, run.workspace(), run.environment(), o.tcId(), key, o.name(), o.app(), o.module(),
                o.subModule(), List.copyOf(o.suites()), o.status(), 1, count(o.status(), QaConstants.STATUS_PASSED),
                count(o.status(), QaConstants.STATUS_FAILED), count(o.status(), QaConstants.STATUS_SKIPPED), o.durationMs(),
                run.startedAt(), run.id(), run.release(), run.reportUrl(), failure(o), category(o), run.startedAt(),
                List.of(result(run, o)));
    }

    private static QaTestCase added(QaRunSummary run, QaTestCase c, Outcome o) {
        boolean newest = !run.startedAt().isBefore(c.lastRunAt());
        List<QaTestCaseResult> history = new ArrayList<>(c.history());
        history.add(result(run, o));
        return rebuilt(run, c, o, newest, c.runCount() + 1, c.passCount() + count(o.status(), QaConstants.STATUS_PASSED),
                c.failCount() + count(o.status(), QaConstants.STATUS_FAILED),
                c.skipCount() + count(o.status(), QaConstants.STATUS_SKIPPED), history);
    }

    /** A repeat upload: only the aggregates that still show this run are touched; null for the others. */
    private static QaTestCase corrected(QaRunSummary run, QaTestCase c, Outcome o) {
        if (!run.id().equals(c.lastRunId())) {
            return null;
        }
        List<QaTestCaseResult> history = new ArrayList<>(c.history());
        history.removeIf(r -> run.id().equals(r.runId()));
        history.add(result(run, o));
        return rebuilt(run, c, o, true, c.runCount(),
                c.passCount() - count(c.latestStatus(), QaConstants.STATUS_PASSED) + count(o.status(), QaConstants.STATUS_PASSED),
                c.failCount() - count(c.latestStatus(), QaConstants.STATUS_FAILED) + count(o.status(), QaConstants.STATUS_FAILED),
                c.skipCount() - count(c.latestStatus(), QaConstants.STATUS_SKIPPED) + count(o.status(), QaConstants.STATUS_SKIPPED),
                history);
    }

    private static QaTestCase rebuilt(QaRunSummary run, QaTestCase c, Outcome o, boolean newest, int runCount, int pass,
                                      int fail, int skip, List<QaTestCaseResult> history) {
        Set<String> suites = new LinkedHashSet<>(c.suites());
        suites.addAll(o.suites());
        List<QaTestCaseResult> kept = history.stream()
                .sorted(Comparator.comparing(QaTestCaseResult::startedAt).reversed()).limit(QaConstants.MAX_HISTORY).toList();
        return new QaTestCase(c.id(), c.workspace(), c.environment(), o.tcId() != null ? o.tcId() : c.tcId(), c.testKey(),
                newest ? o.name() : c.name(), newest ? o.app() : c.app(), newest ? o.module() : c.module(),
                newest ? o.subModule() : c.subModule(), List.copyOf(suites), newest ? o.status() : c.latestStatus(),
                runCount, pass, fail, skip, newest ? o.durationMs() : c.lastDurationMs(),
                newest ? run.startedAt() : c.lastRunAt(), newest ? run.id() : c.lastRunId(),
                newest ? run.release() : c.lastRelease(), newest ? run.reportUrl() : c.lastReportUrl(),
                newest ? failure(o) : c.lastFailureMessage(),
                newest ? category(o) : c.failureCategory(), c.firstSeenAt(), kept);
    }

    private static QaTestCaseResult result(QaRunSummary run, Outcome o) {
        return new QaTestCaseResult(run.id(), run.release(), run.startedAt(), o.status(), o.durationMs(), failure(o), run.reportUrl(), o.evidence());
    }

    private static String failure(Outcome o) {
        return QaConstants.STATUS_FAILED.equals(o.status()) ? o.failureMessage() : null;
    }

    private static String category(Outcome o) {
        if (!QaConstants.STATUS_FAILED.equals(o.status())) {
            return null;
        }
        String category = QaFailureClassifier.classify(o.failureMessage());
        return category == null ? QaConstants.CATEGORY_OTHER : category;
    }

    private static int count(String status, String wanted) {
        return wanted.equals(status) ? 1 : 0;
    }
}
