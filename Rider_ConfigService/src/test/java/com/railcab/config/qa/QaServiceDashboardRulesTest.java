package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.config.qa.application.QaReleaseAllocator;
import com.railcab.config.qa.application.QaService;
import com.railcab.config.qa.domain.QaRun;
import com.railcab.config.qa.domain.QaRunCommand;
import com.railcab.config.qa.domain.QaRunCommand.ScenarioCommand;
import com.railcab.config.qa.domain.QaRunFilter;
import com.railcab.config.qa.domain.QaRunSummary;
import com.railcab.config.qa.domain.QaTestCase;
import com.railcab.config.qa.domain.QaValidationException;
import com.railcab.configtest.support.MutableClock;

/**
 * What recording a run does for the dashboard: workspace and suite defaults, the idempotency key with the workspace, the
 * release rules, and the test case aggregates.
 */
class QaServiceDashboardRulesTest {

    private static final Instant DAY1 = Instant.parse("2026-10-26T08:00:00Z");

    private final QaFakes.Runs runs = new QaFakes.Runs();
    private final QaFakes.TestCases testCases = new QaFakes.TestCases();
    private final MutableClock clock = new MutableClock(DAY1);
    private final QaService service = new QaService(runs, new QaDocumentsStub(), testCases, new QaReleaseAllocator(runs), QaFakes.endpoints(), clock);

    private static ScenarioCommand sc(String name, String status, String... tags) {
        return new ScenarioCommand("login.feature", name, List.of(tags), null, status, 10L,
                "FAILED".equals(status) ? "Expected 200 but was 401" : null, null, null, null, null, null, null, null);
    }

    private static QaRunCommand cmd(String env, String job, int build, String workspace, String release, String suite,
                                    String tags, Instant at, ScenarioCommand... scenarios) {
        return new QaRunCommand(env, tags, job, build, null, at, 5000L, null, release, suite, workspace, null, null, null, 
                List.of(scenarios));
    }

    private QaRunSummary record(String env, int build, String workspace, String release, Instant at, ScenarioCommand... s) {
        return service.record(cmd(env, "qa-job", build, workspace, release, null, "@regression", at, s));
    }

    // ---- defaults ----

    @Test
    void anOldStyleUploadGetsTheApiWorkspaceAnOtherSuiteAndADerivedRelease() {
        QaRunCommand old = new QaRunCommand("qa", "@A10", "job", 1, null, DAY1, 1L, null, null, null, null, null, null, null, 
                List.of(sc("one", "PASSED", "@uam")));
        QaRunSummary s = service.record(old);
        assertThat(s.workspace()).isEqualTo("API");
        assertThat(s.suite()).isEqualTo("OTHER");
        assertThat(s.release()).isEqualTo("QA_CUSTOM_OCT26_R1");
        assertThat(s.testSetId()).isNull();
    }

    @Test
    void theSuiteComesFromTheTagsUnlessTheUploadSaysSo() {
        assertThat(service.record(cmd("qa", "j", 1, null, null, null, "@smoke", DAY1)).suite()).isEqualTo("SMOKE");
        assertThat(service.record(cmd("qa", "j", 2, null, null, "REGRESSION", "@smoke", DAY1)).suite()).isEqualTo("REGRESSION");
    }

    @Test
    void theUploadedWorkspaceSuiteAndTestSetAreStored() {
        QaRunCommand c = new QaRunCommand("qa", "@smoke", "j", 1, null, DAY1, 1L, null, "QA_SMOKE_OCT26_R1", "SMOKE", "UI",
                "set-1", "user-7", null, List.of());
        QaRunSummary s = service.record(c);
        assertThat(s.workspace()).isEqualTo("UI");
        assertThat(s.testSetId()).isEqualTo("set-1");
        assertThat(s.triggeredBy()).isEqualTo("user-7");
        assertThat(s.release()).isEqualTo("QA_SMOKE_OCT26_R1");
    }

    // ---- idempotency key with the workspace ----

    @Test
    void oneBuildPublishesOneRunPerWorkspace() {
        QaRunSummary ui = record("qa", 5, "UI", null, DAY1, sc("a", "PASSED"));
        QaRunSummary api = record("qa", 5, "API", null, DAY1, sc("b", "PASSED"));
        assertThat(runs.store).hasSize(2);
        assertThat(ui.id()).isNotEqualTo(api.id());
    }

    @Test
    void aRepeatUploadOfTheSameBuildAndWorkspaceReplacesIt() {
        QaRunSummary first = record("qa", 5, "UI", null, DAY1, sc("a", "FAILED"));
        clock.advance(Duration.ofMinutes(3));
        QaRunSummary second = record("qa", 5, "UI", null, DAY1, sc("a", "PASSED"));
        assertThat(runs.store).hasSize(1);
        assertThat(second.id()).isEqualTo(first.id());
        assertThat(second.release()).isEqualTo(first.release());
    }

    // ---- release rules ----

    @Test
    void anExplicitReleaseIsKept() {
        assertThat(record("qa", 1, "UI", "MY_RELEASE_1", DAY1).release()).isEqualTo("MY_RELEASE_1");
    }

    @Test
    void theOtherWorkspaceOfTheSameBuildReusesTheRelease() {
        QaRunSummary ui = record("qa", 9, "UI", null, DAY1, sc("a", "PASSED"));
        QaRunSummary api = record("qa", 9, "API", null, DAY1.plusSeconds(60), sc("b", "PASSED"));
        assertThat(api.release()).isEqualTo(ui.release()).isEqualTo("QA_REG_OCT26_R1");
    }

    @Test
    void aBlankReleaseCountsAsMissing() {
        QaRunSummary ui = record("qa", 9, "UI", "  ", DAY1);
        assertThat(ui.release()).isEqualTo("QA_REG_OCT26_R1");
    }

    @Test
    void eachNewBuildOfTheSameDayEnvironmentAndSuiteGetsTheNextRound() {
        assertThat(record("qa", 1, "UI", null, DAY1).release()).isEqualTo("QA_REG_OCT26_R1");
        assertThat(record("qa", 2, "UI", null, DAY1.plusSeconds(600)).release()).isEqualTo("QA_REG_OCT26_R2");
        assertThat(record("qa", 3, "API", null, DAY1.plusSeconds(1200)).release()).isEqualTo("QA_REG_OCT26_R3");
    }

    @Test
    void theRoundStartsAgainOnANewDayEnvironmentOrSuite() {
        record("qa", 1, "UI", null, DAY1);
        record("qa", 2, "UI", null, DAY1.plusSeconds(60));
        assertThat(record("qa", 3, "UI", null, DAY1.plus(Duration.ofDays(1))).release()).isEqualTo("QA_REG_OCT27_R1");
        assertThat(record("uat", 4, "UI", null, DAY1).release()).isEqualTo("UAT_REG_OCT26_R1");
        QaRunSummary smoke = service.record(cmd("qa", "qa-job", 5, "UI", null, null, "@smoke", DAY1));
        assertThat(smoke.release()).isEqualTo("QA_SMOKE_OCT26_R1");
    }

    @Test
    void theDayIsTheUtcDayOfTheRunStart() {
        Instant lateEvening = Instant.parse("2026-10-26T23:50:00Z");
        Instant justAfterMidnight = Instant.parse("2026-10-27T00:10:00Z");
        assertThat(record("qa", 1, "UI", null, lateEvening).release()).isEqualTo("QA_REG_OCT26_R1");
        assertThat(record("qa", 2, "UI", null, justAfterMidnight).release()).isEqualTo("QA_REG_OCT27_R1");
    }

    // ---- aggregates ----

    @Test
    void recordingARunCreatesAndUpdatesTheTestCaseAggregates() {
        record("qa", 1, "UI", null, DAY1, sc("login works", "FAILED", "@uam", "@regression"), sc("logout works", "PASSED", "@uam"));
        record("qa", 2, "UI", null, DAY1.plusSeconds(3600), sc("login works", "PASSED", "@uam", "@regression"));
        assertThat(testCases.store).hasSize(2);
        QaTestCase login = testCases.store.values().stream().filter(c -> c.name().equals("login works")).findFirst().orElseThrow();
        assertThat(login.runCount()).isEqualTo(2);
        assertThat(login.passCount()).isEqualTo(1);
        assertThat(login.failCount()).isEqualTo(1);
        assertThat(login.latestStatus()).isEqualTo("PASSED");
        assertThat(login.module()).isEqualTo("uam");
        assertThat(login.workspace()).isEqualTo("UI");
        assertThat(login.testKey()).isEqualTo("uam:login:login-works");
        assertThat(login.suites()).containsExactly("REGRESSION");
    }

    @Test
    void theSameTestInAnotherEnvironmentOrWorkspaceIsAnotherAggregate() {
        record("qa", 1, "UI", null, DAY1, sc("x", "PASSED", "@uam"));
        record("uat", 2, "UI", null, DAY1, sc("x", "PASSED", "@uam"));
        record("qa", 3, "API", null, DAY1, sc("x", "PASSED", "@uam"));
        assertThat(testCases.store).hasSize(3);
    }

    @Test
    void aRepeatUploadDoesNotCountTheRunTwice() {
        record("qa", 1, "UI", null, DAY1, sc("x", "FAILED", "@uam"));
        record("qa", 1, "UI", null, DAY1, sc("x", "PASSED", "@uam"));
        QaTestCase x = testCases.store.values().iterator().next();
        assertThat(x.runCount()).isEqualTo(1);
        assertThat(x.failCount()).isZero();
        assertThat(x.passCount()).isEqualTo(1);
    }

    @Test
    void anUploadWithoutScenariosTouchesNoAggregate() {
        record("qa", 1, "UI", null, DAY1);
        assertThat(testCases.store).isEmpty();
    }

    @Test
    void theTestCaseNumberAndAppFromTheUploadReachTheAggregate() {
        ScenarioCommand screen = new ScenarioCommand("screens-riderweb.feature", "ROU_RW_036 Screen wallet.agent_load",
                List.of("@ROU_RW_036", "@riderweb", "@wallet", "@screen-wallet.agent_load", "@regression"), null, "PASSED", 5L,
                null, "ROU_RW_036", null, "riderweb", null, null, null, null);
        record("qa", 1, "UI", null, DAY1, screen);
        QaTestCase c = testCases.store.values().iterator().next();
        assertThat(c.tcId()).isEqualTo("ROU_RW_036");
        assertThat(c.testKey()).isEqualTo("riderweb:wallet.agent_load");
        assertThat(c.app()).isEqualTo("riderweb");
        assertThat(c.subModule()).isEqualTo("wallet.agent_load");
    }

    // ---- reading ----

    @Test
    void readingARunFillsTheKeysOfScenariosStoredBeforeTheDashboard() {
        QaRunSummary s = record("qa", 1, "UI", null, DAY1);
        runs.save(new QaRun(s, List.of(new com.railcab.config.qa.domain.QaScenario("login.feature", "Old one",
                List.of("@wallet"), null, "PASSED", 1, null, null, null, null, null, null, null))));
        QaRun stored = service.get(s.id());
        assertThat(stored.scenarios().get(0).testKey()).isEqualTo("wallet:login:old-one");
        assertThat(stored.scenarios().get(0).module()).isEqualTo("wallet");
    }

    @Test
    void listFiltersByWorkspaceSuiteAndRelease() {
        record("qa", 1, "UI", "REL_A", DAY1);
        record("qa", 2, "API", "REL_A", DAY1);
        record("qa", 3, "API", "REL_B", DAY1);
        assertThat(service.list(new QaRunFilter(null, "API", null, null, null, null), 0, 10).totalElements()).isEqualTo(2);
        assertThat(service.list(new QaRunFilter(null, null, null, "REL_A", null, null), 0, 10).totalElements()).isEqualTo(2);
        assertThat(service.list(new QaRunFilter(null, "UI", "REGRESSION", "REL_A", null, null), 0, 10).totalElements()).isEqualTo(1);
        assertThat(service.list(new QaRunFilter(null, null, "SMOKE", null, null, null), 0, 10).totalElements()).isZero();
    }

    @Test
    void listRefusesAnUnknownWorkspaceOrSuite() {
        assertThatThrownBy(() -> service.list(new QaRunFilter(null, "WEB", null, null, null, null), 0, 10))
                .isInstanceOf(QaValidationException.class);
        assertThatThrownBy(() -> service.list(new QaRunFilter(null, null, "FAST", null, null, null), 0, 10))
                .isInstanceOf(QaValidationException.class);
    }

    @Test
    void invalidDashboardFieldsAreRefused() {
        QaRunCommand badWorkspace = cmd("qa", "j", 1, "WEB", null, null, "@a", DAY1);
        QaRunCommand badSuite = cmd("qa", "j", 1, null, null, "FAST", "@a", DAY1);
        QaRunCommand badRelease = cmd("qa", "j", 1, null, "lower case!", null, "@a", DAY1);
        QaRunCommand badTc = cmd("qa", "j", 1, null, null, null, "@a", DAY1,
                new ScenarioCommand("f", "n", null, null, "PASSED", 1L, null, "TC_RW_001", null, null, null, null, null, null));
        for (QaRunCommand bad : List.of(badWorkspace, badSuite, badRelease, badTc)) {
            assertThatThrownBy(() -> service.record(bad)).isInstanceOf(QaValidationException.class);
        }
        assertThat(runs.store).isEmpty();
        assertThat(testCases.store).isEmpty();
    }

    /** Documents are not under test here. */
    private static final class QaDocumentsStub implements com.railcab.config.qa.domain.QaDocumentRepository {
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
