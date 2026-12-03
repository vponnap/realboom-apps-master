package com.railcab.config.qa.application;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.railcab.config.qa.domain.QaRunSummary;

/**
 * Read models of the QA dashboard, already in the shape the API returns (see docs/QA_DASHBOARD_DESIGN.md section 4.1).
 * Plain records: no framework types, no user-facing text (the web app translates codes).
 */
public final class QaDashboardModels {

    private QaDashboardModels() {
    }

    /** Counts, percentages (one decimal) and the average time of a group of tests. */
    public record Totals(long total, long passed, long failed, long skipped, double successPct, double failurePct,
                         double skippedPct, long avgDurationMs) {
    }

    /** Counts of a group of test cases by latest status. */
    public record StatusTotals(long total, long passed, long failed, long skipped) {
    }

    /** One release in the release chart. */
    public record ReleasePoint(String release, String workspace, String suite, String environment, Instant startedAt,
                               long passed, long failed, long skipped, long total) {
    }

    /** One day in the execution trend. */
    public record TrendPoint(LocalDate date, long passed, long failed, long skipped, long runs) {
    }

    /** Scenarios run up to and including one day. */
    public record VolumePoint(LocalDate date, long cumulativeScenarios) {
    }

    /** The overview screen. */
    public record Overview(String mode, Totals totals, List<ReleasePoint> releases, List<TrendPoint> trend,
                           List<VolumePoint> volume) {
    }

    /** A module and its sub-modules, for the filter bars. */
    public record ModuleFacet(String module, List<String> subModules) {
    }

    /** What the filter bars offer. */
    public record Filters(List<ModuleFacet> modules, List<String> environments, List<String> releases,
                          List<String> suites) {
    }

    /** One row of the test case table. */
    public record TestCaseRow(String id, String tcId, String testKey, String name, String app, String module,
                              String subModule, String environment, List<String> suites, String status, int iteration,
                              int passCount, int failCount, int skipCount, long durationMs, Instant lastRunAt,
                              String lastRunId, String release, String reportUrl, String failureCategory,
                              String failureMessage) {
    }

    /** One page of the test case table. */
    public record TestCasePage(StatusTotals totals, List<TestCaseRow> items, int page, int size, long totalElements,
                               int totalPages) {
    }

    /** One result in a test case's history. */
    public record HistoryPoint(String runId, String release, Instant startedAt, String status, long durationMs,
                               String failureMessage, String reportUrl, List<com.railcab.config.qa.domain.QaEvidence> evidence) {
    }

    /** One test case with its newest results. */
    public record TestCaseDetail(TestCaseRow testCase, List<HistoryPoint> history) {
    }

    /** Failures of one category. */
    public record CategoryCount(String category, long count) {
    }

    /** Failed and total test cases of one module. */
    public record ModuleFailures(String module, long failed, long total) {
    }

    /** A test case that fails often. */
    public record FailingCase(String id, String tcId, String testKey, String name, String module, int failCount,
                              int runCount, String failureCategory, String failureMessage, Instant lastRunAt) {
    }

    /** A test case that both passed and failed. */
    public record FlakyCase(String id, String tcId, String testKey, String name, String module, int passCount,
                            int failCount) {
    }

    /** The failure analysis screen. */
    public record FailureAnalysis(long totalFailed, List<CategoryCount> byCategory, List<ModuleFailures> byModule,
                                  List<FailingCase> topFailing, List<FlakyCase> flaky) {
    }

    /** The newest run of a test set. */
    public record TestSetExecution(String testSetId, String name, String suite, String workspace, QaRunSummary lastRun,
                                   StatusTotals totals) {
    }

    /** The release before the one summarised. */
    public record PreviousRelease(String release, Totals totals) {
    }

    /** Passed, failed and total test cases of one module. */
    public record ModuleTotals(String module, long passed, long failed, long total) {
    }

    /** The executive summary screen. */
    public record ExecutiveSummary(Instant generatedAt, String workspace, String release, String environment,
                                   Totals totals, PreviousRelease previousRelease, List<String> headline,
                                   List<TestCaseRow> topRisks, List<TestCaseRow> slowest, List<ModuleTotals> modules) {
    }

    /** Answer of a portal-started run. */
    public record TriggerResult(String release, boolean queued, String queueUrl) {
    }
}
