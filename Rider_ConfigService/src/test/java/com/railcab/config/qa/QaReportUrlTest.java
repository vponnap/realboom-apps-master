package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.railcab.config.qa.application.QaReleaseAllocator;
import com.railcab.config.qa.application.QaService;
import com.railcab.config.qa.domain.QaRunCommand;
import com.railcab.config.qa.domain.QaRunSummary;
import com.railcab.config.qa.domain.QaRunValidator;
import com.railcab.config.qa.domain.QaTestCase;
import com.railcab.config.qa.domain.QaUrls;
import com.railcab.config.qa.domain.QaValidationException;
import com.railcab.configtest.support.MutableClock;

/** The link to the Allure report of a run: validation, storage, repeat uploads and the test case aggregates. */
class QaReportUrlTest {

    private static final Instant T1 = Instant.parse("2026-10-26T08:00:00Z");
    private static final Instant T2 = Instant.parse("2026-10-27T08:00:00Z");
    private static final String REPORT_1 = "https://jenkins.example/job/qa/12/allure/";
    private static final String REPORT_2 = "https://reports.example/qa/13/index.html";

    private final QaFakes.Runs runs = new QaFakes.Runs();
    private final QaFakes.TestCases testCases = new QaFakes.TestCases();
    private final QaService service = new QaService(runs, new QaDocumentsNone(), testCases, new QaReleaseAllocator(runs), QaFakes.endpoints(),
            new MutableClock(T1));

    private static QaRunCommand run(int build, Instant at, String reportUrl, String status) {
        return new QaRunCommand("qa", "@regression", "job", build, null, at, 1L, null, "QA_REG_OCT26_R1", "REGRESSION", "UI", null,
                null, reportUrl, List.of(new QaRunCommand.ScenarioCommand("a.feature", "A", List.of("@uam"), null, status, 5L,
                        "FAILED".equals(status) ? "boom" : null, null, null, null, null, null, null, null)));
    }

    private static List<String> problems(String reportUrl) {
        try {
            QaRunValidator.validate(run(1, T1, reportUrl, "PASSED"));
            return List.of();
        } catch (QaValidationException e) {
            return e.getProblems();
        }
    }

    // ---- validation ----

    @ParameterizedTest
    @ValueSource(strings = {"http://reports.example/a", "https://reports.example/allure/12/index.html", "HTTPS://Reports.Example/x",
            "https://10.0.0.5:8443/report?run=7#top"})
    void httpAndHttpsAddressesAreAccepted(String url) {
        assertThat(problems(url)).isEmpty();
    }

    @Test
    void anAbsentOrBlankAddressIsAccepted() {
        assertThat(problems(null)).isEmpty();
        assertThat(problems("")).isEmpty();
        assertThat(problems("   ")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ftp://reports.example/a", "javascript:alert(1)", "file:///etc/passwd", "data:text/html,<b>x</b>",
            "/allure/12/", "reports.example/allure", "https://", "https:///nohost", "http://exa mple.com/", " https://reports.example/a",
            "https://reports.example/a ", "not a url"})
    void otherSchemesAndBrokenAddressesAreRefused(String url) {
        assertThat(problems(url)).containsExactly("reportUrl: must be an http or https address");
    }

    @Test
    void anAddressOverFiveHundredCharactersIsRefused() {
        String atLimit = "https://reports.example/" + "a".repeat(500 - "https://reports.example/".length());
        assertThat(atLimit).hasSize(500);
        assertThat(problems(atLimit)).isEmpty();
        assertThat(problems(atLimit + "a")).containsExactly("reportUrl: at most 500 characters");
    }

    @Test
    void theUrlHelperHandlesNullAndBlank() {
        assertThat(QaUrls.isHttpUrl(null)).isFalse();
        assertThat(QaUrls.isHttpUrl("")).isFalse();
        assertThat(QaUrls.isHttpUrl("https://a.example")).isTrue();
    }

    // ---- storage ----

    @Test
    void theAddressIsStoredOnTheRunSummary() {
        QaRunSummary s = service.record(run(1, T1, REPORT_1, "PASSED"));
        assertThat(s.reportUrl()).isEqualTo(REPORT_1);
        assertThat(runs.store.get(0).summary().reportUrl()).isEqualTo(REPORT_1);
    }

    @Test
    void aRunWithoutAnAddressHasNone() {
        assertThat(service.record(run(1, T1, null, "PASSED")).reportUrl()).isNull();
        assertThat(service.record(run(2, T1, "  ", "PASSED")).reportUrl()).isNull();
    }

    @Test
    void aRepeatUploadWithoutAnAddressKeepsTheStoredOne() {
        service.record(run(1, T1, REPORT_1, "FAILED"));
        QaRunSummary again = service.record(run(1, T1, null, "PASSED"));
        assertThat(again.reportUrl()).isEqualTo(REPORT_1);
        assertThat(runs.store).hasSize(1);
        assertThat(runs.store.get(0).summary().reportUrl()).isEqualTo(REPORT_1);
    }

    @Test
    void aRepeatUploadWithANewAddressReplacesIt() {
        service.record(run(1, T1, REPORT_1, "FAILED"));
        assertThat(service.record(run(1, T1, REPORT_2, "PASSED")).reportUrl()).isEqualTo(REPORT_2);
    }

    @Test
    void theOtherWorkspaceOfABuildHasItsOwnAddress() {
        service.record(run(1, T1, REPORT_1, "PASSED"));
        QaRunCommand api = new QaRunCommand("qa", "@regression", "job", 1, null, T1, 1L, null, null, "REGRESSION", "API", null, null,
                REPORT_2, List.of());
        assertThat(service.record(api).reportUrl()).isEqualTo(REPORT_2);
        assertThat(runs.store).hasSize(2);
    }

    // ---- test case aggregates ----

    @Test
    void theTestCaseKeepsTheReportOfItsNewestRunAndEachResultItsOwn() {
        service.record(run(1, T1, REPORT_1, "FAILED"));
        service.record(run(2, T2, REPORT_2, "PASSED"));
        QaTestCase c = testCases.store.values().iterator().next();
        assertThat(c.lastReportUrl()).isEqualTo(REPORT_2);
        assertThat(c.history()).extracting(h -> h.reportUrl()).containsExactly(REPORT_2, REPORT_1);
    }

    @Test
    void aLateUploadOfAnOlderRunDoesNotReplaceTheNewestReport() {
        service.record(run(2, T2, REPORT_2, "PASSED"));
        service.record(run(1, T1, REPORT_1, "FAILED"));
        QaTestCase c = testCases.store.values().iterator().next();
        assertThat(c.lastReportUrl()).isEqualTo(REPORT_2);
        assertThat(c.history()).extracting(h -> h.reportUrl()).containsExactly(REPORT_2, REPORT_1);
    }

    @Test
    void aRepeatUploadUpdatesTheReportOfTheTestCaseThatStillShowsThatRun() {
        service.record(run(1, T1, null, "FAILED"));
        assertThat(testCases.store.values().iterator().next().lastReportUrl()).isNull();
        service.record(run(1, T1, REPORT_1, "FAILED"));
        QaTestCase c = testCases.store.values().iterator().next();
        assertThat(c.lastReportUrl()).isEqualTo(REPORT_1);
        assertThat(c.history()).hasSize(1);
        assertThat(c.history().get(0).reportUrl()).isEqualTo(REPORT_1);
    }

    @Test
    void anInvalidAddressStoresNothing() {
        assertThatThrownBy(() -> service.record(run(1, T1, "javascript:alert(1)", "PASSED"))).isInstanceOf(QaValidationException.class);
        assertThat(runs.store).isEmpty();
        assertThat(testCases.store).isEmpty();
    }

    private static final class QaDocumentsNone implements com.railcab.config.qa.domain.QaDocumentRepository {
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
