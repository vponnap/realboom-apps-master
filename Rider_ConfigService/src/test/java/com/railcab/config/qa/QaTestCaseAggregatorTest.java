package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.railcab.config.qa.domain.QaRunSummary;
import com.railcab.config.qa.domain.QaScenario;
import com.railcab.config.qa.domain.QaTestCase;
import com.railcab.config.qa.domain.QaTestCaseAggregator;

/** How runs are folded into the test case aggregates: counts, latest fields, history, repeat uploads. */
class QaTestCaseAggregatorTest {

    private static final Instant T1 = Instant.parse("2026-10-20T08:00:00Z");
    private static final Instant T2 = Instant.parse("2026-10-21T08:00:00Z");
    private static final Instant T3 = Instant.parse("2026-10-22T08:00:00Z");

    private final AtomicInteger counter = new AtomicInteger();
    private final Supplier<String> ids = () -> "id-" + counter.incrementAndGet();

    private static QaRunSummary run(String id, Instant at, String release) {
        return new QaRunSummary(id, "qa", "@regression", "PASSED", 0, 0, 0, 0, 1000, at, "job", 1, null, null, at, release,
                "REGRESSION", "UI", null, null, null);
    }

    private static QaScenario sc(String key, String status, String message, long ms, String... tags) {
        return new QaScenario("f.feature", "Name of " + key, List.of(tags), null, status, ms, message, null, key, "riderweb",
                "wallet", "wallet.home", null);
    }

    private Map<String, QaTestCase> index(List<QaTestCase> rows) {
        Map<String, QaTestCase> m = new HashMap<>();
        rows.forEach(r -> m.put(r.testKey(), r));
        return m;
    }

    private List<QaTestCase> apply(QaRunSummary run, boolean replacement, Map<String, QaTestCase> existing, QaScenario... s) {
        return QaTestCaseAggregator.apply(run, List.of(s), replacement, existing, ids);
    }

    @Test
    void aFirstRunCreatesOneAggregatePerTestKey() {
        List<QaTestCase> rows = apply(run("r1", T1, "QA_REG_OCT20_R1"), false, Map.of(),
                sc("a", "PASSED", null, 100, "@regression", "@smoke"), sc("b", "FAILED", "Expected x but was y", 50, "@regression"),
                sc("c", "SKIPPED", null, 0));
        assertThat(rows).hasSize(3);
        QaTestCase a = index(rows).get("a");
        assertThat(a.id()).startsWith("id-");
        assertThat(a.workspace()).isEqualTo("UI");
        assertThat(a.environment()).isEqualTo("qa");
        assertThat(a.runCount()).isEqualTo(1);
        assertThat(a.passCount()).isEqualTo(1);
        assertThat(a.failCount()).isZero();
        assertThat(a.suites()).containsExactly("REGRESSION", "SMOKE");
        assertThat(a.latestStatus()).isEqualTo("PASSED");
        assertThat(a.lastRunId()).isEqualTo("r1");
        assertThat(a.lastRelease()).isEqualTo("QA_REG_OCT20_R1");
        assertThat(a.firstSeenAt()).isEqualTo(T1);
        assertThat(a.history()).hasSize(1);
        QaTestCase b = index(rows).get("b");
        assertThat(b.failCount()).isEqualTo(1);
        assertThat(b.lastFailureMessage()).isEqualTo("Expected x but was y");
        assertThat(b.failureCategory()).isEqualTo("ASSERTION");
        assertThat(index(rows).get("c").skipCount()).isEqualTo(1);
        assertThat(index(rows).get("c").suites()).containsExactly("OTHER");
    }

    @Test
    void aFailureWithoutAMessageIsCategoryOther() {
        QaTestCase b = apply(run("r1", T1, "R"), false, Map.of(), sc("b", "FAILED", null, 1)).get(0);
        assertThat(b.failureCategory()).isEqualTo("OTHER");
        assertThat(b.lastFailureMessage()).isNull();
    }

    @Test
    void aLaterRunAddsOneToTheCountsAndReplacesTheLatestFields() {
        Map<String, QaTestCase> first = index(apply(run("r1", T1, "R1"), false, Map.of(), sc("a", "FAILED", "boom", 10)));
        QaTestCase second = apply(run("r2", T2, "R2"), false, first, sc("a", "PASSED", null, 20, "@smoke")).get(0);
        assertThat(second.id()).isEqualTo(first.get("a").id());
        assertThat(second.runCount()).isEqualTo(2);
        assertThat(second.passCount()).isEqualTo(1);
        assertThat(second.failCount()).isEqualTo(1);
        assertThat(second.latestStatus()).isEqualTo("PASSED");
        assertThat(second.lastFailureMessage()).isNull();
        assertThat(second.failureCategory()).isNull();
        assertThat(second.lastDurationMs()).isEqualTo(20);
        assertThat(second.lastRunId()).isEqualTo("r2");
        assertThat(second.lastRelease()).isEqualTo("R2");
        assertThat(second.firstSeenAt()).isEqualTo(T1);
        assertThat(second.suites()).containsExactly("OTHER", "SMOKE");
        assertThat(second.history()).extracting(h -> h.runId()).containsExactly("r2", "r1");
    }

    @Test
    void aLateUploadOfAnOlderRunCountsButDoesNotReplaceTheLatestFields() {
        Map<String, QaTestCase> newest = index(apply(run("r2", T2, "R2"), false, Map.of(), sc("a", "PASSED", null, 20)));
        QaTestCase merged = apply(run("r1", T1, "R1"), false, newest, sc("a", "FAILED", "boom", 10)).get(0);
        assertThat(merged.runCount()).isEqualTo(2);
        assertThat(merged.failCount()).isEqualTo(1);
        assertThat(merged.latestStatus()).isEqualTo("PASSED");
        assertThat(merged.lastRunId()).isEqualTo("r2");
        assertThat(merged.lastDurationMs()).isEqualTo(20);
        assertThat(merged.history()).extracting(h -> h.runId()).containsExactly("r2", "r1");
    }

    @Test
    void aRepeatUploadCorrectsTheCountsWithoutAddingARun() {
        Map<String, QaTestCase> first = index(apply(run("r1", T1, "R1"), false, Map.of(), sc("a", "FAILED", "boom", 10)));
        QaTestCase fixed = apply(run("r1", T1, "R1"), true, first, sc("a", "PASSED", null, 12)).get(0);
        assertThat(fixed.runCount()).isEqualTo(1);
        assertThat(fixed.failCount()).isZero();
        assertThat(fixed.passCount()).isEqualTo(1);
        assertThat(fixed.latestStatus()).isEqualTo("PASSED");
        assertThat(fixed.lastFailureMessage()).isNull();
        assertThat(fixed.lastDurationMs()).isEqualTo(12);
        assertThat(fixed.history()).hasSize(1);
        assertThat(fixed.history().get(0).status()).isEqualTo("PASSED");
    }

    @Test
    void aRepeatUploadLeavesTestCasesThatALaterRunTookOver() {
        Map<String, QaTestCase> afterTwoRuns = index(apply(run("r1", T1, "R1"), false, Map.of(), sc("a", "FAILED", "boom", 10)));
        afterTwoRuns = index(apply(run("r2", T2, "R2"), false, afterTwoRuns, sc("a", "PASSED", null, 10)));
        assertThat(apply(run("r1", T1, "R1"), true, afterTwoRuns, sc("a", "PASSED", null, 10))).isEmpty();
    }

    @Test
    void aRepeatUploadCanAddATestCaseThatWasNotThereBefore() {
        Map<String, QaTestCase> first = index(apply(run("r1", T1, "R1"), false, Map.of(), sc("a", "PASSED", null, 1)));
        List<QaTestCase> rows = apply(run("r1", T1, "R1"), true, first, sc("a", "PASSED", null, 1), sc("new", "FAILED", "x", 1));
        assertThat(rows).extracting(QaTestCase::testKey).containsExactlyInAnyOrder("a", "new");
        assertThat(index(rows).get("new").runCount()).isEqualTo(1);
    }

    @Test
    void examplesOfOneOutlineCountOnceAndTheWorstStatusWins() {
        QaScenario passed = sc("o", "PASSED", null, 100, "@smoke");
        QaScenario failed = sc("o", "FAILED", "first failure", 50, "@regression");
        QaScenario failedAgain = sc("o", "FAILED", "second failure", 5, "@regression");
        List<QaTestCase> rows = apply(run("r1", T1, "R"), false, Map.of(), passed, failed, failedAgain);
        assertThat(rows).hasSize(1);
        QaTestCase o = rows.get(0);
        assertThat(o.runCount()).isEqualTo(1);
        assertThat(o.latestStatus()).isEqualTo("FAILED");
        assertThat(o.failCount()).isEqualTo(1);
        assertThat(o.lastDurationMs()).isEqualTo(155);
        assertThat(o.lastFailureMessage()).isEqualTo("first failure");
        assertThat(o.suites()).containsExactly("SMOKE", "REGRESSION");
        QaTestCase skippedOnly = apply(run("r1", T1, "R"), false, Map.of(), sc("s", "SKIPPED", null, 1), sc("s", "SKIPPED", null, 1)).get(0);
        assertThat(skippedOnly.latestStatus()).isEqualTo("SKIPPED");
        QaTestCase passedAndSkipped = apply(run("r1", T1, "R"), false, Map.of(), sc("p", "SKIPPED", null, 1), sc("p", "PASSED", null, 1)).get(0);
        assertThat(passedAndSkipped.latestStatus()).isEqualTo("PASSED");
    }

    @Test
    void theHistoryKeepsTheNewestTwentyResults() {
        Map<String, QaTestCase> state = Map.of();
        for (int i = 0; i < 25; i++) {
            state = index(apply(run("r" + i, T1.plusSeconds(i * 60L), "R"), false, state, sc("a", "PASSED", null, 1)));
        }
        QaTestCase a = state.get("a");
        assertThat(a.runCount()).isEqualTo(25);
        assertThat(a.history()).hasSize(20);
        assertThat(a.history().get(0).runId()).isEqualTo("r24");
        assertThat(a.history().get(19).runId()).isEqualTo("r5");
    }

    @Test
    void theTestCaseNumberIsKeptOnceKnownAndUpdatedWhenItChanges() {
        QaScenario withNumber = new QaScenario("f", "n", List.of(), null, "PASSED", 1, null, "ROU_RW_001", "a", "riderweb", "wallet", "x", null);
        QaScenario withoutNumber = sc("a", "PASSED", null, 1);
        Map<String, QaTestCase> first = index(apply(run("r1", T1, "R"), false, Map.of(), withNumber));
        QaTestCase second = apply(run("r2", T2, "R"), false, first, withoutNumber).get(0);
        assertThat(second.tcId()).isEqualTo("ROU_RW_001");
        QaScenario renumbered = new QaScenario("f", "n", List.of(), null, "PASSED", 1, null, "ROU_RW_002", "a", "riderweb", "wallet", "x", null);
        assertThat(apply(run("r3", T3, "R"), false, index(List.of(second)), renumbered).get(0).tcId()).isEqualTo("ROU_RW_002");
    }

    @Test
    void anEmptyRunChangesNothing() {
        assertThat(QaTestCaseAggregator.apply(run("r1", T1, "R"), new ArrayList<>(), false, Map.of(), ids)).isEmpty();
    }
}
