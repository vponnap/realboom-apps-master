package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.config.qa.application.QaDashboardModels.ExecutiveSummary;
import com.railcab.config.qa.application.QaDashboardModels.FailureAnalysis;
import com.railcab.config.qa.application.QaDashboardModels.Filters;
import com.railcab.config.qa.application.QaDashboardModels.Overview;
import com.railcab.config.qa.application.QaDashboardModels.TestCaseDetail;
import com.railcab.config.qa.application.QaDashboardModels.TestCasePage;
import com.railcab.config.qa.application.QaDashboardModels.TestCaseRow;
import com.railcab.config.qa.application.QaDashboardModels.TestSetExecution;
import com.railcab.config.qa.application.QaDashboardQuery;
import com.railcab.config.qa.application.QaDashboardService;
import com.railcab.config.qa.application.QaReleaseAllocator;
import com.railcab.config.qa.application.QaService;
import com.railcab.config.qa.domain.QaRunCommand;
import com.railcab.config.qa.domain.QaRunCommand.ScenarioCommand;
import com.railcab.config.qa.domain.QaTestCaseNotFoundException;
import com.railcab.config.qa.domain.QaTestSet;
import com.railcab.config.qa.domain.QaValidationException;
import com.railcab.configtest.support.MutableClock;

/**
 * The read side of the dashboard over a small, known history of three UI runs in qa:
 * <pre>
 *   R1 (Oct 20): Login works P, Logout works F(assert), Add money F(timeout)
 *   R2 (Oct 21): Login works P, Logout works F(assert), Add money P, Withdraw money SKIPPED
 *   R3 (Oct 22): Login works P, Logout works P, Add money F(timeout), Withdraw money P
 * </pre>
 */
class QaDashboardServiceTest {

    private static final Instant OCT20 = Instant.parse("2026-10-20T08:00:00Z");
    private static final Instant OCT21 = Instant.parse("2026-10-21T08:00:00Z");
    private static final Instant OCT22 = Instant.parse("2026-10-22T08:00:00Z");

    private final QaFakes.Runs runs = new QaFakes.Runs();
    private final QaFakes.TestCases cases = new QaFakes.TestCases();
    private final QaFakes.TestSets sets = new QaFakes.TestSets();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-10-23T09:00:00Z"));
    private final QaService recorder = new QaService(runs, new NoDocuments(), cases, new QaReleaseAllocator(runs), QaFakes.endpoints(), clock);
    private final QaDashboardService dashboard = new QaDashboardService(runs, cases, sets, clock);

    private static ScenarioCommand s(String feature, String name, String status, String module, String message) {
        return new ScenarioCommand(feature, name, List.of("@" + module, "@regression"), null, status, 10L, message, null, null,
                null, null, null, null, null);
    }

    private static ScenarioCommand login(String status) {
        return s("login.feature", "Login works", status, "uam", null);
    }

    private static ScenarioCommand logout(String status) {
        return s("login.feature", "Logout works", status, "uam", "FAILED".equals(status) ? "Expected 200 but was 500" : null);
    }

    private static ScenarioCommand addMoney(String status) {
        return s("wallet.feature", "Add money", status, "wallet", "FAILED".equals(status) ? "TimeoutException waiting" : null);
    }

    private static ScenarioCommand withdraw(String status) {
        return s("wallet.feature", "Withdraw money", status, "wallet", null);
    }

    private void run(int build, String release, Instant at, String env, String workspace, String testSetId,
                     ScenarioCommand... scenarios) {
        recorder.record(new QaRunCommand(env, "@regression", "job", build, null, at, 5000L, null, release, "REGRESSION",
                workspace, testSetId, null, null, List.of(scenarios)));
    }

    @BeforeEach
    void history() {
        run(1, "QA_REG_OCT20_R1", OCT20, "qa", "UI", null, login("PASSED"), logout("FAILED"), addMoney("FAILED"));
        run(2, "QA_REG_OCT21_R1", OCT21, "qa", "UI", null, login("PASSED"), logout("FAILED"), addMoney("PASSED"), withdraw("SKIPPED"));
        run(3, "QA_REG_OCT22_R1", OCT22, "qa", "UI", null, login("PASSED"), logout("PASSED"), addMoney("FAILED"), withdraw("PASSED"));
    }

    private static QaDashboardQuery ui() {
        return QaDashboardQuery.of("UI", null, null, null, null, null, null, null, null, null);
    }

    // ---- query ----

    @Test
    void theQueryDefaultsToTheUiWorkspaceAndRefusesBadValues() {
        assertThat(QaDashboardQuery.of(null, null, null, null, null, null, null, null, null, null).workspace()).isEqualTo("UI");
        assertThat(QaDashboardQuery.of(" ", "qa", "", "R", "uam", "x", "FAILED", "t", "2026-10-20", "2026-10-21").to())
                .isEqualTo(Instant.parse("2026-10-22T00:00:00Z"));
        assertThatThrownBy(() -> QaDashboardQuery.of("WEB", "prod", "FAST", null, null, null, "BROKEN", "q".repeat(101),
                "yesterday", "2026-13-40")).isInstanceOfSatisfying(QaValidationException.class,
                        e -> assertThat(e.getProblems()).hasSize(7));
    }

    // ---- overview ----

    @Test
    void uniqueModeCountsTheLatestStatusOfEachTestCase() {
        Overview o = dashboard.overview(ui(), null);
        assertThat(o.mode()).isEqualTo("unique");
        assertThat(o.totals().total()).isEqualTo(4);
        assertThat(o.totals().passed()).isEqualTo(3);
        assertThat(o.totals().failed()).isEqualTo(1);
        assertThat(o.totals().skipped()).isZero();
        assertThat(o.totals().successPct()).isEqualTo(75.0);
        assertThat(o.totals().failurePct()).isEqualTo(25.0);
        assertThat(o.totals().avgDurationMs()).isEqualTo(10);
    }

    @Test
    void overallModeCountsEveryScenarioRun() {
        Overview o = dashboard.overview(ui(), "overall");
        assertThat(o.mode()).isEqualTo("overall");
        assertThat(o.totals().total()).isEqualTo(11);
        assertThat(o.totals().passed()).isEqualTo(6);
        assertThat(o.totals().failed()).isEqualTo(4);
        assertThat(o.totals().skipped()).isEqualTo(1);
        assertThat(o.totals().skippedPct()).isEqualTo(9.1);
        assertThat(o.totals().avgDurationMs()).isEqualTo(1363);
    }

    @Test
    void theReleaseChartTheTrendAndTheVolumeRunOldestToNewest() {
        Overview o = dashboard.overview(ui(), "overall");
        assertThat(o.releases()).extracting(r -> r.release()).containsExactly("QA_REG_OCT20_R1", "QA_REG_OCT21_R1", "QA_REG_OCT22_R1");
        assertThat(o.releases().get(1).passed()).isEqualTo(2);
        assertThat(o.releases().get(1).failed()).isEqualTo(1);
        assertThat(o.releases().get(1).skipped()).isEqualTo(1);
        assertThat(o.releases().get(1).total()).isEqualTo(4);
        assertThat(o.trend()).extracting(t -> t.date()).containsExactly(LocalDate.of(2026, 10, 20), LocalDate.of(2026, 10, 21),
                LocalDate.of(2026, 10, 22));
        assertThat(o.trend().get(0).failed()).isEqualTo(2);
        assertThat(o.trend().get(0).runs()).isEqualTo(1);
        assertThat(o.volume()).extracting(v -> v.cumulativeScenarios()).containsExactly(3L, 7L, 11L);
    }

    @Test
    void theReleaseChartIsNotNarrowedByTheReleaseFilterButTheTotalsAre() {
        QaDashboardQuery q = QaDashboardQuery.of("UI", null, null, "QA_REG_OCT21_R1", null, null, null, null, null, null);
        Overview o = dashboard.overview(q, "overall");
        assertThat(o.totals().total()).isEqualTo(4);
        assertThat(o.releases()).hasSize(3);
    }

    @Test
    void theDateRangeNarrowsEverything() {
        QaDashboardQuery q = QaDashboardQuery.of("UI", null, null, null, null, null, null, null, "2026-10-21", null);
        Overview o = dashboard.overview(q, "overall");
        assertThat(o.releases()).hasSize(2);
        assertThat(o.trend()).hasSize(2);
        assertThat(o.totals().total()).isEqualTo(8);
        assertThat(o.volume()).extracting(v -> v.cumulativeScenarios()).containsExactly(4L, 8L);
    }

    @Test
    void aWorkspaceOrEnvironmentWithoutRunsGivesZerosNotErrors() {
        Overview none = dashboard.overview(QaDashboardQuery.of("API", null, null, null, null, null, null, null, null, null), "unique");
        assertThat(none.totals().total()).isZero();
        assertThat(none.totals().successPct()).isZero();
        assertThat(none.releases()).isEmpty();
        assertThat(none.trend()).isEmpty();
        assertThat(none.volume()).isEmpty();
        assertThat(dashboard.overview(QaDashboardQuery.of("UI", "uat", null, null, null, null, null, null, null, null), "overall")
                .totals().total()).isZero();
    }

    @Test
    void anUnknownModeIsRefused() {
        assertThatThrownBy(() -> dashboard.overview(ui(), "median")).isInstanceOf(QaValidationException.class);
    }

    @Test
    void onlyTheNewestTwelveReleasesAreCharted() {
        for (int i = 0; i < 14; i++) {
            run(100 + i, "QA_REG_NOV" + i + "_R1", OCT22.plusSeconds(86400L * (i + 1)), "qa", "UI", null, login("PASSED"));
        }
        Overview o = dashboard.overview(ui(), "overall");
        assertThat(o.releases()).hasSize(12);
        assertThat(o.releases().get(11).release()).isEqualTo("QA_REG_NOV13_R1");
    }

    @Test
    void theTrendKeepsTheNewestNinetyDaysAndTheVolumeStillCountsTheEarlierOnes() {
        for (int i = 1; i <= 94; i++) {
            run(200 + i, "QA_REG_D" + i + "_R1", OCT22.plusSeconds(86400L * i), "qa", "UI", null, login("PASSED"));
        }
        Overview o = dashboard.overview(ui(), "overall");
        assertThat(o.trend()).hasSize(90);
        assertThat(o.volume()).hasSize(90);
        assertThat(o.volume().get(0).cumulativeScenarios()).isEqualTo(16);
        assertThat(o.volume().get(89).cumulativeScenarios()).isEqualTo(105);
    }

    // ---- filters ----

    @Test
    void filtersListModulesSubModulesEnvironmentsReleasesAndSuites() {
        Filters f = dashboard.filters("UI");
        assertThat(f.modules()).extracting(m -> m.module()).containsExactly("uam", "wallet");
        assertThat(f.modules().get(0).subModules()).containsExactly("login");
        assertThat(f.modules().get(1).subModules()).containsExactly("wallet");
        assertThat(f.environments()).containsExactly("qa");
        assertThat(f.releases()).containsExactly("QA_REG_OCT22_R1", "QA_REG_OCT21_R1", "QA_REG_OCT20_R1");
        assertThat(f.suites()).containsExactly("REGRESSION", "SMOKE", "OTHER");
        assertThat(dashboard.filters(null).modules()).hasSize(2);
        assertThat(dashboard.filters("API").modules()).isEmpty();
        assertThatThrownBy(() -> dashboard.filters("WEB")).isInstanceOf(QaValidationException.class);
    }

    // ---- test case table ----

    @Test
    void theTestCaseTablePagesAndCountsByStatus() {
        TestCasePage page = dashboard.testCases(ui(), 0, 2);
        assertThat(page.items()).hasSize(2);
        assertThat(page.totalElements()).isEqualTo(4);
        assertThat(page.totalPages()).isEqualTo(2);
        assertThat(page.size()).isEqualTo(2);
        assertThat(page.totals().total()).isEqualTo(4);
        assertThat(page.totals().passed()).isEqualTo(3);
        assertThat(page.totals().failed()).isEqualTo(1);
        assertThat(dashboard.testCases(ui(), 1, 2).items()).hasSize(2);
        assertThat(dashboard.testCases(ui(), 2, 2).items()).isEmpty();
    }

    @Test
    void theStatusFilterNarrowsTheRowsButNotTheTabCounts() {
        QaDashboardQuery failed = QaDashboardQuery.of("UI", null, null, null, null, null, "FAILED", null, null, null);
        TestCasePage page = dashboard.testCases(failed, 0, 20);
        assertThat(page.items()).extracting(TestCaseRow::name).containsExactly("Add money");
        assertThat(page.totalElements()).isEqualTo(1);
        assertThat(page.totals().total()).isEqualTo(4);
    }

    @Test
    void textModuleAndSuiteFiltersWork() {
        assertThat(dashboard.testCases(QaDashboardQuery.of("UI", null, null, null, null, null, null, "MONEY", null, null), 0, 20)
                .items()).extracting(TestCaseRow::name).containsExactlyInAnyOrder("Add money", "Withdraw money");
        assertThat(dashboard.testCases(QaDashboardQuery.of("UI", null, null, null, "uam", null, null, null, null, null), 0, 20)
                .totalElements()).isEqualTo(2);
        assertThat(dashboard.testCases(QaDashboardQuery.of("UI", null, null, null, null, "wallet", null, null, null, null), 0, 20)
                .totalElements()).isEqualTo(2);
        assertThat(dashboard.testCases(QaDashboardQuery.of("UI", null, "SMOKE", null, null, null, null, null, null, null), 0, 20)
                .totalElements()).isZero();
        assertThat(dashboard.testCases(QaDashboardQuery.of("UI", null, "REGRESSION", null, null, null, null, null, null, null), 0, 20)
                .totalElements()).isEqualTo(4);
    }

    @Test
    void theSizeIsClampedAndANegativePageIsTheFirst() {
        assertThat(dashboard.testCases(ui(), -4, 0).size()).isEqualTo(1);
        assertThat(dashboard.testCases(ui(), -4, 0).page()).isZero();
        assertThat(dashboard.testCases(ui(), 0, 5000).size()).isEqualTo(50);
    }

    @Test
    void aRowCarriesTheIterationAndTheNewestResult() {
        TestCaseRow row = dashboard.testCases(QaDashboardQuery.of("UI", null, null, null, null, null, null, "Add money", null, null), 0, 20)
                .items().get(0);
        assertThat(row.iteration()).isEqualTo(3);
        assertThat(row.passCount()).isEqualTo(1);
        assertThat(row.failCount()).isEqualTo(2);
        assertThat(row.status()).isEqualTo("FAILED");
        assertThat(row.release()).isEqualTo("QA_REG_OCT22_R1");
        assertThat(row.failureCategory()).isEqualTo("TIMEOUT");
        assertThat(row.failureMessage()).contains("TimeoutException");
        assertThat(row.module()).isEqualTo("wallet");
        assertThat(row.environment()).isEqualTo("qa");
    }

    @Test
    void exportReturnsTheFilteredRows() {
        assertThat(dashboard.exportRows(ui())).hasSize(4);
        assertThat(dashboard.exportRows(QaDashboardQuery.of("UI", null, null, null, null, null, "FAILED", null, null, null))).hasSize(1);
    }

    @Test
    void oneTestCaseShowsItsHistoryNewestFirst() {
        String id = dashboard.testCases(QaDashboardQuery.of("UI", null, null, null, null, null, null, "Logout", null, null), 0, 5)
                .items().get(0).id();
        TestCaseDetail detail = dashboard.testCase(id);
        assertThat(detail.testCase().name()).isEqualTo("Logout works");
        assertThat(detail.history()).extracting(h -> h.status()).containsExactly("PASSED", "FAILED", "FAILED");
        assertThat(detail.history().get(0).release()).isEqualTo("QA_REG_OCT22_R1");
        assertThat(detail.history().get(1).failureMessage()).isEqualTo("Expected 200 but was 500");
    }

    @Test
    void anUnknownTestCaseIsNotFoundAndDeleteRemovesIt() {
        assertThatThrownBy(() -> dashboard.testCase("nope")).isInstanceOf(QaTestCaseNotFoundException.class);
        assertThatThrownBy(() -> dashboard.deleteTestCase("nope")).isInstanceOf(QaTestCaseNotFoundException.class);
        String id = dashboard.exportRows(ui()).get(0).id();
        dashboard.deleteTestCase(id);
        assertThat(dashboard.exportRows(ui())).hasSize(3);
        assertThatThrownBy(() -> dashboard.testCase(id)).isInstanceOf(QaTestCaseNotFoundException.class);
    }

    // ---- failures ----

    @Test
    void failureAnalysisGroupsByCategoryAndModule() {
        FailureAnalysis f = dashboard.failures(ui());
        assertThat(f.totalFailed()).isEqualTo(1);
        assertThat(f.byCategory()).extracting(c -> c.category(), c -> c.count()).containsExactly(
                org.assertj.core.groups.Tuple.tuple("TIMEOUT", 1L));
        assertThat(f.byModule()).extracting(m -> m.module(), m -> m.failed(), m -> m.total()).containsExactly(
                org.assertj.core.groups.Tuple.tuple("wallet", 1L, 2L), org.assertj.core.groups.Tuple.tuple("uam", 0L, 2L));
        assertThat(f.topFailing()).extracting(c -> c.name()).containsExactlyInAnyOrder("Logout works", "Add money");
        assertThat(f.topFailing()).allMatch(c -> c.failCount() == 2 && c.runCount() == 3);
        assertThat(f.flaky()).extracting(c -> c.name()).containsExactlyInAnyOrder("Logout works", "Add money");
        assertThat(f.flaky()).allMatch(c -> c.passCount() == 1 && c.failCount() == 2);
    }

    @Test
    void failureAnalysisCanBeNarrowedToAModule() {
        FailureAnalysis f = dashboard.failures(QaDashboardQuery.of("UI", null, null, null, "uam", null, null, null, null, null));
        assertThat(f.totalFailed()).isZero();
        assertThat(f.byModule()).extracting(m -> m.module()).containsExactly("uam");
        assertThat(f.topFailing()).extracting(c -> c.name()).containsExactly("Logout works");
    }

    @Test
    void failureAnalysisOfAnEmptyWorkspaceIsEmpty() {
        FailureAnalysis f = dashboard.failures(QaDashboardQuery.of("API", null, null, null, null, null, null, null, null, null));
        assertThat(f.totalFailed()).isZero();
        assertThat(f.byCategory()).isEmpty();
        assertThat(f.topFailing()).isEmpty();
        assertThat(f.flaky()).isEmpty();
    }

    // ---- executions by test set ----

    @Test
    void executionsShowTheNewestRunOfEachTestSet() {
        QaTestSet withRuns = sets.save(new QaTestSet("set-1", "Wallet", "UI", "REGRESSION", "@wallet", "", "u", OCT20, OCT20, null));
        sets.save(new QaTestSet("set-2", "Never run", "UI", "SMOKE", "@smoke", "", "u", OCT20, OCT20, null));
        run(10, "QA_REG_OCT22_R2", OCT22.plusSeconds(60), "qa", "UI", "set-1", addMoney("PASSED"), withdraw("PASSED"));
        run(11, "QA_REG_OCT22_R3", OCT22.plusSeconds(120), "qa", "UI", "set-1", addMoney("FAILED"));
        List<TestSetExecution> executions = dashboard.testSetExecutions();
        assertThat(executions).extracting(e -> e.name()).containsExactly("Never run", "Wallet");
        TestSetExecution never = executions.get(0);
        assertThat(never.lastRun()).isNull();
        assertThat(never.totals().total()).isZero();
        TestSetExecution wallet = executions.get(1);
        assertThat(wallet.testSetId()).isEqualTo(withRuns.id());
        assertThat(wallet.lastRun().jenkinsBuildNumber()).isEqualTo(11);
        assertThat(wallet.totals().failed()).isEqualTo(1);
        assertThat(wallet.totals().total()).isEqualTo(1);
    }

    @Test
    void noTestSetsMeansNoExecutions() {
        assertThat(dashboard.testSetExecutions()).isEmpty();
    }

    // ---- executive summary ----

    @Test
    void theSummaryIsOfTheNewestReleaseComparedWithTheOneBefore() {
        ExecutiveSummary s = dashboard.executiveSummary(ui());
        assertThat(s.release()).isEqualTo("QA_REG_OCT22_R1");
        assertThat(s.totals().total()).isEqualTo(4);
        assertThat(s.totals().failed()).isEqualTo(1);
        assertThat(s.previousRelease().release()).isEqualTo("QA_REG_OCT21_R1");
        assertThat(s.previousRelease().totals().failed()).isEqualTo(1);
        assertThat(s.headline()).containsExactly("FAILURES_SAME");
        assertThat(s.generatedAt()).isEqualTo(clock.instant());
        assertThat(s.topRisks()).extracting(TestCaseRow::name).containsExactly("Add money");
        assertThat(s.slowest()).hasSize(4);
        assertThat(s.modules()).extracting(m -> m.module(), m -> m.passed(), m -> m.failed(), m -> m.total()).containsExactly(
                org.assertj.core.groups.Tuple.tuple("uam", 2L, 0L, 2L), org.assertj.core.groups.Tuple.tuple("wallet", 1L, 1L, 2L));
    }

    @Test
    void theHeadlineSaysWhetherFailuresWentUpOrDown() {
        QaDashboardQuery r2 = QaDashboardQuery.of("UI", null, null, "QA_REG_OCT21_R1", null, null, null, null, null, null);
        assertThat(dashboard.executiveSummary(r2).headline()).containsExactly("FAILURES_DOWN");
        QaDashboardQuery r1 = QaDashboardQuery.of("UI", null, null, "QA_REG_OCT20_R1", null, null, null, null, null, null);
        ExecutiveSummary first = dashboard.executiveSummary(r1);
        assertThat(first.previousRelease()).isNull();
        assertThat(first.headline()).containsExactly("FAILURES_PRESENT", "NO_PREVIOUS_RELEASE");
        run(20, "QA_REG_OCT23_R1", OCT22.plusSeconds(86400), "qa", "UI", null, login("FAILED"), logout("FAILED"), addMoney("FAILED"));
        assertThat(dashboard.executiveSummary(ui()).headline()).containsExactly("FAILURES_UP");
    }

    @Test
    void aGreenReleaseIsAllGreen() {
        QaFakes.Runs freshRuns = new QaFakes.Runs();
        QaFakes.TestCases freshCases = new QaFakes.TestCases();
        QaService rec = new QaService(freshRuns, new NoDocuments(), freshCases, new QaReleaseAllocator(freshRuns), QaFakes.endpoints(), clock);
        rec.record(new QaRunCommand("qa", "@smoke", "j", 1, null, OCT20, 1L, null, "QA_SMOKE_OCT20_R1", "SMOKE", "UI", null, null, null, 
                List.of(login("PASSED"))));
        ExecutiveSummary s = new QaDashboardService(freshRuns, freshCases, sets, clock).executiveSummary(ui());
        assertThat(s.headline()).containsExactly("ALL_GREEN", "NO_PREVIOUS_RELEASE");
    }

    @Test
    void withoutRunsOrWithAnUnknownReleaseTheSummaryIsNoRuns() {
        ExecutiveSummary none = dashboard.executiveSummary(QaDashboardQuery.of("API", null, null, null, null, null, null, null, null, null));
        assertThat(none.headline()).containsExactly("NO_RUNS");
        assertThat(none.release()).isNull();
        assertThat(none.totals().total()).isZero();
        assertThat(none.topRisks()).isEmpty();
        ExecutiveSummary unknown = dashboard.executiveSummary(
                QaDashboardQuery.of("UI", null, null, "NO_SUCH_RELEASE", null, null, null, null, null, null));
        assertThat(unknown.headline()).containsExactly("NO_RUNS");
        assertThat(unknown.release()).isEqualTo("NO_SUCH_RELEASE");
    }

    /** Documents are not under test here. */
    private static final class NoDocuments implements com.railcab.config.qa.domain.QaDocumentRepository {
        @Override
        public void save(com.railcab.config.qa.domain.QaDocument document) {
        }

        @Override
        public java.util.Optional<com.railcab.config.qa.domain.QaDocument> findByName(String name) {
            return java.util.Optional.empty();
        }

        @Override

        public boolean deleteByName(String name) {

            return false;

        }


        @Override
        public List<com.railcab.config.qa.domain.QaDocumentInfo> findInfos(String category, int limit) {
            return List.of();
        }
    }
}
