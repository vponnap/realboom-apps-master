package com.railcab.config.qa.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.railcab.config.qa.application.QaDashboardModels.CategoryCount;
import com.railcab.config.qa.application.QaDashboardModels.ExecutiveSummary;
import com.railcab.config.qa.application.QaDashboardModels.FailingCase;
import com.railcab.config.qa.application.QaDashboardModels.FailureAnalysis;
import com.railcab.config.qa.application.QaDashboardModels.Filters;
import com.railcab.config.qa.application.QaDashboardModels.FlakyCase;
import com.railcab.config.qa.application.QaDashboardModels.HistoryPoint;
import com.railcab.config.qa.application.QaDashboardModels.ModuleFacet;
import com.railcab.config.qa.application.QaDashboardModels.ModuleFailures;
import com.railcab.config.qa.application.QaDashboardModels.ModuleTotals;
import com.railcab.config.qa.application.QaDashboardModels.Overview;
import com.railcab.config.qa.application.QaDashboardModels.PreviousRelease;
import com.railcab.config.qa.application.QaDashboardModels.ReleasePoint;
import com.railcab.config.qa.application.QaDashboardModels.StatusTotals;
import com.railcab.config.qa.application.QaDashboardModels.TestCaseDetail;
import com.railcab.config.qa.application.QaDashboardModels.TestCasePage;
import com.railcab.config.qa.application.QaDashboardModels.TestCaseRow;
import com.railcab.config.qa.application.QaDashboardModels.TestSetExecution;
import com.railcab.config.qa.application.QaDashboardModels.Totals;
import com.railcab.config.qa.application.QaDashboardModels.TrendPoint;
import com.railcab.config.qa.application.QaDashboardModels.VolumePoint;
import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaFacetRow;
import com.railcab.config.qa.domain.QaRunFilter;
import com.railcab.config.qa.domain.QaRunRepository;
import com.railcab.config.qa.domain.QaRunSummary;
import com.railcab.config.qa.domain.QaTestCase;
import com.railcab.config.qa.domain.QaTestCaseFilter;
import com.railcab.config.qa.domain.QaTestCaseNotFoundException;
import com.railcab.config.qa.domain.QaTestCaseRepository;
import com.railcab.config.qa.domain.QaTestCaseSlice;
import com.railcab.config.qa.domain.QaTestSet;
import com.railcab.config.qa.domain.QaTestSetRepository;
import com.railcab.config.qa.domain.QaValidationException;

/**
 * Read side of the QA dashboard: overview, filters, test case table, failure analysis, test set executions and the
 * executive summary. Everything is computed from the run summaries (newest 500) and the test case aggregates (at most
 * 5000), so no request reads scenario bodies. Platform-wide data: nothing here is tenant scoped.
 */
@Service
public class QaDashboardService {

    private static final String MODE_OVERALL = "overall";
    private static final String MODE_UNIQUE = "unique";

    private final QaRunRepository runs;
    private final QaTestCaseRepository testCases;
    private final QaTestSetRepository testSets;
    private final Clock clock;

    public QaDashboardService(QaRunRepository runs, QaTestCaseRepository testCases, QaTestSetRepository testSets,
                              Clock clock) {
        this.runs = runs;
        this.testCases = testCases;
        this.testSets = testSets;
        this.clock = clock;
    }

    /**
     * KPI tiles, release chart and trends.
     *
     * @param query the filters
     * @param mode  {@code unique} (latest status of each distinct test case, the default) or {@code overall} (every
     *              scenario run in the range)
     * @throws QaValidationException when the mode is unknown
     */
    public Overview overview(QaDashboardQuery query, String mode) {
        String safeMode = mode == null || mode.isBlank() ? MODE_UNIQUE : mode.strip();
        if (!MODE_UNIQUE.equals(safeMode) && !MODE_OVERALL.equals(safeMode)) {
            throw new QaValidationException(List.of("mode: must be overall or unique"));
        }
        QaRunFilter charts = query.toRunFilter().withoutRelease();
        List<QaRunSummary> newestFirst = runs.findRecent(charts, QaConstants.MAX_OVERVIEW_RUNS);
        Totals totals = MODE_UNIQUE.equals(safeMode) ? uniqueTotals(query)
                : runTotals(runs.findRecent(query.toRunFilter(), QaConstants.MAX_OVERVIEW_RUNS));
        List<ReleasePoint> releases = releasePoints(newestFirst);
        List<TrendPoint> trend = trend(newestFirst);
        return new Overview(safeMode, totals, releases, trend, volume(trend, newestFirst));
    }

    /** What the filter bars offer for a workspace. */
    public Filters filters(String workspace) {
        QaDashboardQuery q = QaDashboardQuery.of(workspace, null, null, null, null, null, null, null, null, null);
        Map<String, TreeSet<String>> modules = new TreeMap<>();
        TreeSet<String> environments = new TreeSet<>();
        for (QaFacetRow row : testCases.findFacetRows(q.workspace(), QaConstants.MAX_ANALYSIS_ROWS)) {
            modules.computeIfAbsent(row.module(), k -> new TreeSet<>()).add(row.subModule());
            environments.add(row.environment());
        }
        List<String> releases = runs.findRecent(new QaRunFilter(null, q.workspace(), null, null, null, null),
                QaConstants.MAX_OVERVIEW_RUNS).stream().map(QaRunSummary::release).distinct()
                .limit(QaConstants.MAX_FILTER_RELEASES).toList();
        return new Filters(modules.entrySet().stream().map(e -> new ModuleFacet(e.getKey(), List.copyOf(e.getValue()))).toList(),
                List.copyOf(environments), releases, QaConstants.SUITE_ORDER);
    }

    /**
     * One page of the test case table.
     *
     * @param query the filters
     * @param page  zero-based page
     * @param size  requested size, clamped to 1..50
     */
    public TestCasePage testCases(QaDashboardQuery query, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), QaConstants.MAX_PAGE_SIZE);
        QaTestCaseFilter filter = query.toTestCaseFilter();
        QaTestCaseSlice slice = testCases.search(filter, safePage, safeSize);
        StatusTotals totals = statusTotals(testCases.counts(filter));
        int totalPages = (int) Math.ceil(slice.totalElements() / (double) safeSize);
        return new TestCasePage(totals, slice.items().stream().map(QaDashboardService::row).toList(), safePage, safeSize,
                slice.totalElements(), totalPages);
    }

    /** The filtered test cases for a file export, at most {@link QaConstants#MAX_EXPORT_ROWS}. */
    public List<TestCaseRow> exportRows(QaDashboardQuery query) {
        return testCases.search(query.toTestCaseFilter(), 0, QaConstants.MAX_EXPORT_ROWS).items().stream()
                .map(QaDashboardService::row).toList();
    }

    /** @throws QaTestCaseNotFoundException when no test case has this id */
    public TestCaseDetail testCase(String id) {
        QaTestCase c = testCases.findById(id).orElseThrow(QaTestCaseNotFoundException::new);
        return new TestCaseDetail(row(c), c.history().stream().map(h -> new HistoryPoint(h.runId(), h.release(),
                h.startedAt(), h.status(), h.durationMs(), h.failureMessage(), h.reportUrl(), h.evidence())).toList());
    }

    /** @throws QaTestCaseNotFoundException when no test case has this id */
    public void deleteTestCase(String id) {
        if (!testCases.deleteById(id)) {
            throw new QaTestCaseNotFoundException();
        }
    }

    /** Failures by category and module, the test cases that fail most, and the flaky ones. */
    public FailureAnalysis failures(QaDashboardQuery query) {
        List<QaTestCase> all = testCases.findForAnalysis(query.toTestCaseFilter().withStatus(null),
                QaConstants.MAX_ANALYSIS_ROWS);
        List<QaTestCase> failedNow = all.stream().filter(c -> QaConstants.STATUS_FAILED.equals(c.latestStatus())).toList();
        List<CategoryCount> byCategory = failedNow.stream()
                .collect(Collectors.groupingBy(c -> c.failureCategory() == null ? QaConstants.CATEGORY_OTHER : c.failureCategory(),
                        Collectors.counting()))
                .entrySet().stream().map(e -> new CategoryCount(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(CategoryCount::count).reversed().thenComparing(CategoryCount::category)).toList();
        List<ModuleFailures> byModule = all.stream().collect(Collectors.groupingBy(QaTestCase::module)).entrySet().stream()
                .map(e -> new ModuleFailures(e.getKey(),
                        e.getValue().stream().filter(c -> QaConstants.STATUS_FAILED.equals(c.latestStatus())).count(),
                        e.getValue().size()))
                .sorted(Comparator.comparingLong(ModuleFailures::failed).reversed().thenComparing(ModuleFailures::module)).toList();
        List<FailingCase> top = all.stream().filter(c -> c.failCount() > 0)
                .sorted(Comparator.comparingInt(QaTestCase::failCount).reversed()
                        .thenComparing(QaTestCase::lastRunAt, Comparator.reverseOrder()))
                .limit(QaConstants.MAX_LIST_ITEMS)
                .map(c -> new FailingCase(c.id(), c.tcId(), c.testKey(), c.name(), c.module(), c.failCount(), c.runCount(),
                        c.failureCategory(), c.lastFailureMessage(), c.lastRunAt())).toList();
        List<FlakyCase> flaky = all.stream().filter(c -> c.passCount() > 0 && c.failCount() > 0)
                .sorted(Comparator.comparingInt(QaTestCase::failCount).reversed().thenComparing(QaTestCase::testKey))
                .limit(QaConstants.MAX_LIST_ITEMS)
                .map(c -> new FlakyCase(c.id(), c.tcId(), c.testKey(), c.name(), c.module(), c.passCount(), c.failCount()))
                .toList();
        return new FailureAnalysis(failedNow.size(), byCategory, byModule, top, flaky);
    }

    /** The newest run of every test set. */
    public List<TestSetExecution> testSetExecutions() {
        List<QaTestSet> sets = testSets.findAll(QaConstants.MAX_TEST_SETS);
        if (sets.isEmpty()) {
            return List.of();
        }
        Map<String, QaRunSummary> latest = new LinkedHashMap<>();
        for (QaRunSummary run : runs.findRecentByTestSets(sets.stream().map(QaTestSet::id).toList(),
                QaConstants.MAX_OVERVIEW_RUNS)) {
            latest.putIfAbsent(run.testSetId(), run);
        }
        return sets.stream().map(s -> {
            QaRunSummary run = latest.get(s.id());
            StatusTotals totals = run == null ? new StatusTotals(0, 0, 0, 0)
                    : new StatusTotals(run.total(), run.passed(), run.failed(), run.skipped());
            return new TestSetExecution(s.id(), s.name(), s.suite(), s.workspace(), run, totals);
        }).toList();
    }

    /**
     * The one-page summary of a release (the newest one unless a release is given), compared with the release before it.
     */
    public ExecutiveSummary executiveSummary(QaDashboardQuery query) {
        QaRunFilter base = new QaRunFilter(query.environment(), query.workspace(), null, null, null, null);
        List<QaRunSummary> newestFirst = runs.findRecent(base, QaConstants.MAX_OVERVIEW_RUNS);
        List<String> order = newestFirst.stream().map(QaRunSummary::release).distinct().toList();
        String release = query.release() != null ? query.release() : order.isEmpty() ? null : order.get(0);
        List<QaTestCase> all = testCases.findForAnalysis(new QaTestCaseFilter(query.workspace(), query.environment(), null,
                null, null, null, null, null, null, null), QaConstants.MAX_ANALYSIS_ROWS);
        if (release == null || !order.contains(release)) {
            return new ExecutiveSummary(clock.instant(), query.workspace(), release, query.environment(), runTotals(List.of()),
                    null, List.of("NO_RUNS"), List.of(), List.of(), modules(all));
        }
        Totals totals = runTotals(newestFirst.stream().filter(r -> release.equals(r.release())).toList());
        int at = order.indexOf(release);
        PreviousRelease previous = at + 1 < order.size() ? new PreviousRelease(order.get(at + 1),
                runTotals(newestFirst.stream().filter(r -> order.get(at + 1).equals(r.release())).toList())) : null;
        List<TestCaseRow> risks = all.stream().filter(c -> QaConstants.STATUS_FAILED.equals(c.latestStatus()))
                .sorted(Comparator.comparingInt(QaTestCase::failCount).reversed().thenComparing(QaTestCase::testKey))
                .limit(QaConstants.MAX_RISKS).map(QaDashboardService::row).toList();
        List<TestCaseRow> slowest = all.stream()
                .sorted(Comparator.comparingLong(QaTestCase::lastDurationMs).reversed().thenComparing(QaTestCase::testKey))
                .limit(QaConstants.MAX_SLOWEST).map(QaDashboardService::row).toList();
        return new ExecutiveSummary(clock.instant(), query.workspace(), release, query.environment(), totals, previous,
                headline(totals, previous), risks, slowest, modules(all));
    }

    private Totals uniqueTotals(QaDashboardQuery query) {
        QaTestCaseFilter filter = query.toTestCaseFilter().withStatus(null);
        StatusTotals counts = statusTotals(testCases.counts(filter));
        List<QaTestCase> rows = testCases.findForAnalysis(filter, QaConstants.MAX_ANALYSIS_ROWS);
        long avg = rows.isEmpty() ? 0 : rows.stream().mapToLong(QaTestCase::lastDurationMs).sum() / rows.size();
        return totals(counts.passed(), counts.failed(), counts.skipped(), avg);
    }

    private static Totals runTotals(List<QaRunSummary> runs) {
        long passed = runs.stream().mapToLong(QaRunSummary::passed).sum();
        long failed = runs.stream().mapToLong(QaRunSummary::failed).sum();
        long skipped = runs.stream().mapToLong(QaRunSummary::skipped).sum();
        long scenarios = passed + failed + skipped;
        long avg = scenarios == 0 ? 0 : runs.stream().mapToLong(QaRunSummary::durationMs).sum() / scenarios;
        return totals(passed, failed, skipped, avg);
    }

    private static Totals totals(long passed, long failed, long skipped, long avgDurationMs) {
        long total = passed + failed + skipped;
        return new Totals(total, passed, failed, skipped, pct(passed, total), pct(failed, total), pct(skipped, total),
                avgDurationMs);
    }

    private static double pct(long part, long total) {
        return total == 0 ? 0.0 : Math.round(part * 1000.0 / total) / 10.0;
    }

    private static StatusTotals statusTotals(com.railcab.config.qa.domain.QaStatusCounts c) {
        return new StatusTotals(c.total(), c.passed(), c.failed(), c.skipped());
    }

    /** Oldest to newest, at most 12 releases. */
    private static List<ReleasePoint> releasePoints(List<QaRunSummary> newestFirst) {
        Map<String, ReleasePoint> byRelease = new LinkedHashMap<>();
        for (int i = newestFirst.size() - 1; i >= 0; i--) {
            QaRunSummary r = newestFirst.get(i);
            String key = r.release() + "|" + r.workspace();
            ReleasePoint p = byRelease.get(key);
            byRelease.put(key, p == null
                    ? new ReleasePoint(r.release(), r.workspace(), r.suite(), r.environment(), r.startedAt(), r.passed(),
                            r.failed(), r.skipped(), r.total())
                    : new ReleasePoint(p.release(), p.workspace(), p.suite(), p.environment(),
                            p.startedAt().isBefore(r.startedAt()) ? p.startedAt() : r.startedAt(), p.passed() + r.passed(),
                            p.failed() + r.failed(), p.skipped() + r.skipped(), p.total() + r.total()));
        }
        List<ReleasePoint> all = new ArrayList<>(byRelease.values());
        return all.subList(Math.max(0, all.size() - QaConstants.MAX_RELEASES_IN_CHART), all.size());
    }

    /** Per UTC day, oldest to newest, at most 90 days. */
    private static List<TrendPoint> trend(List<QaRunSummary> newestFirst) {
        Map<LocalDate, long[]> byDay = new TreeMap<>();
        for (QaRunSummary r : newestFirst) {
            long[] a = byDay.computeIfAbsent(r.startedAt().atZone(ZoneOffset.UTC).toLocalDate(), d -> new long[4]);
            a[0] += r.passed();
            a[1] += r.failed();
            a[2] += r.skipped();
            a[3]++;
        }
        List<TrendPoint> all = byDay.entrySet().stream()
                .map(e -> new TrendPoint(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2], e.getValue()[3])).toList();
        return all.subList(Math.max(0, all.size() - QaConstants.MAX_TREND_DAYS), all.size());
    }

    /** Scenarios run so far at the end of each trend day (counting the days before the window too). */
    private static List<VolumePoint> volume(List<TrendPoint> trend, List<QaRunSummary> newestFirst) {
        if (trend.isEmpty()) {
            return List.of();
        }
        LocalDate first = trend.get(0).date();
        long running = newestFirst.stream().filter(r -> r.startedAt().atZone(ZoneOffset.UTC).toLocalDate().isBefore(first))
                .mapToLong(QaRunSummary::total).sum();
        List<VolumePoint> points = new ArrayList<>();
        for (TrendPoint t : trend) {
            running += t.passed() + t.failed() + t.skipped();
            points.add(new VolumePoint(t.date(), running));
        }
        return points;
    }

    private static List<ModuleTotals> modules(List<QaTestCase> all) {
        return all.stream().collect(Collectors.groupingBy(QaTestCase::module, TreeMap::new, Collectors.toList()))
                .entrySet().stream().map(e -> new ModuleTotals(e.getKey(),
                        e.getValue().stream().filter(c -> QaConstants.STATUS_PASSED.equals(c.latestStatus())).count(),
                        e.getValue().stream().filter(c -> QaConstants.STATUS_FAILED.equals(c.latestStatus())).count(),
                        e.getValue().size())).toList();
    }

    /** Codes the web app translates. */
    private static List<String> headline(Totals totals, PreviousRelease previous) {
        List<String> codes = new ArrayList<>();
        if (totals.failed() == 0) {
            codes.add("ALL_GREEN");
        } else if (previous == null) {
            codes.add("FAILURES_PRESENT");
        } else if (totals.failed() > previous.totals().failed()) {
            codes.add("FAILURES_UP");
        } else if (totals.failed() < previous.totals().failed()) {
            codes.add("FAILURES_DOWN");
        } else {
            codes.add("FAILURES_SAME");
        }
        if (previous == null) {
            codes.add("NO_PREVIOUS_RELEASE");
        }
        return codes;
    }

    private static TestCaseRow row(QaTestCase c) {
        return new TestCaseRow(c.id(), c.tcId(), c.testKey(), c.name(), c.app(), c.module(), c.subModule(),
                c.environment(), c.suites(), c.latestStatus(), c.runCount(), c.passCount(), c.failCount(), c.skipCount(),
                c.lastDurationMs(), c.lastRunAt(), c.lastRunId(), c.lastRelease(), c.lastReportUrl(),
                c.failureCategory(), c.lastFailureMessage());
    }
}
