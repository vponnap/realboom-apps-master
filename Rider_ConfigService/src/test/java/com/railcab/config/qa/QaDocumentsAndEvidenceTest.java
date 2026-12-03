package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.railcab.config.qa.application.QaReleaseAllocator;
import com.railcab.config.qa.application.QaService;
import com.railcab.config.qa.domain.QaDocument;
import com.railcab.config.qa.domain.QaDocumentInfo;
import com.railcab.config.qa.domain.QaDocumentNotFoundException;
import com.railcab.config.qa.domain.QaEvidence;
import com.railcab.config.qa.domain.QaRun;
import com.railcab.config.qa.domain.QaRunCommand;
import com.railcab.config.qa.domain.QaRunCommand.ScenarioCommand;
import com.railcab.config.qa.domain.QaRunSummary;
import com.railcab.config.qa.domain.QaScenario;
import com.railcab.config.qa.domain.QaTestCase;
import com.railcab.config.qa.domain.QaValidationException;
import com.railcab.configtest.support.MutableClock;

/** API documents (category and module) and the screenshots (evidence) of scenarios, with in-memory ports. */
class QaDocumentsAndEvidenceTest {

    private static final Instant T1 = Instant.parse("2026-10-26T08:00:00Z");
    private static final Instant T2 = Instant.parse("2026-10-27T08:00:00Z");

    private final QaFakes.Runs runs = new QaFakes.Runs();
    private final QaFakes.TestCases testCases = new QaFakes.TestCases();
    private final QaFakes.Documents documents = new QaFakes.Documents();
    private final MutableClock clock = new MutableClock(T1);
    private final QaService service = new QaService(runs, documents, testCases, new QaReleaseAllocator(runs), QaFakes.endpoints(), clock);

    // ---- documents ----

    @Test
    void aDocumentWithoutACategoryIsAQaDocument() {
        QaDocument saved = service.saveDocument("plan", "Plan", "# v1");
        assertThat(saved.category()).isEqualTo("QA");
        assertThat(saved.module()).isNull();
        QaDocument viaFiveArgs = service.saveDocument("pilot", "Pilot", "x", null, "  ");
        assertThat(viaFiveArgs.category()).isEqualTo("QA");
        assertThat(viaFiveArgs.module()).isNull();
        assertThat(service.saveDocument("other", "Other", "x", " ", null).category()).isEqualTo("QA");
    }

    @Test
    void anApiDocumentNeedsAModuleAndIsNamedApiDashModule() {
        QaDocument doc = service.saveDocument("api-wallet", "Wallet API", "# Wallet", "API", "wallet");
        assertThat(doc.category()).isEqualTo("API");
        assertThat(doc.module()).isEqualTo("wallet");
        assertThat(service.getDocument("api-wallet").markdown()).isEqualTo("# Wallet");
        assertThat(service.saveDocument("api-customer-service", "CS", "x", "API", "customer-service").module()).isEqualTo("customer-service");
    }

    @Test
    void aBadCategoryModuleOrNameIsRefused() {
        assertThatThrownBy(() -> service.saveDocument("api-wallet", "t", "x", "API", null)).isInstanceOfSatisfying(QaValidationException.class,
                e -> assertThat(e.getProblems()).containsExactly("module: required for an API document"));
        assertThatThrownBy(() -> service.saveDocument("api-wallet", "t", "x", "API", " ")).isInstanceOf(QaValidationException.class);
        assertThatThrownBy(() -> service.saveDocument("wallet", "t", "x", "API", "wallet")).isInstanceOfSatisfying(QaValidationException.class,
                e -> assertThat(e.getProblems()).containsExactly("name: an API document is named api-<module>"));
        assertThatThrownBy(() -> service.saveDocument("api-other", "t", "x", "API", "wallet")).isInstanceOf(QaValidationException.class);
        assertThatThrownBy(() -> service.saveDocument("x", "t", "x", "DOCS", null)).isInstanceOfSatisfying(QaValidationException.class,
                e -> assertThat(e.getProblems()).containsExactly("category: must be QA or API"));
        for (String module : new String[] {"Wallet", "1wallet", "wall et", "wallet_x", "m".repeat(61)}) {
            assertThatThrownBy(() -> service.saveDocument("api-x", "t", "x", "API", module)).as(module)
                    .isInstanceOfSatisfying(QaValidationException.class, e -> assertThat(e.getProblems()).anyMatch(p -> p.startsWith("module")));
        }
        assertThatThrownBy(() -> service.saveDocument("plan", "t", "x", "QA", "Bad Module")).isInstanceOf(QaValidationException.class);
        assertThat(documents.store).isEmpty();
    }

    @Test
    void aQaDocumentMayCarryAModule() {
        assertThat(service.saveDocument("plan", "t", "x", "QA", "wallet").module()).isEqualTo("wallet");
    }

    @Test
    void theListCanBeFilteredByCategoryAndShowsCategoryAndModule() {
        service.saveDocument("plan", "Plan", "# v1");
        clock.advance(Duration.ofMinutes(1));
        service.saveDocument("api-wallet", "Wallet API", "# w", "API", "wallet");
        clock.advance(Duration.ofMinutes(1));
        service.saveDocument("api-uam", "UAM API", "# u", "API", "uam");
        List<QaDocumentInfo> all = service.listDocuments();
        assertThat(all).extracting(QaDocumentInfo::name).containsExactly("api-uam", "api-wallet", "plan");
        assertThat(all.get(0).category()).isEqualTo("API");
        assertThat(all.get(0).module()).isEqualTo("uam");
        assertThat(all.get(2).category()).isEqualTo("QA");
        assertThat(service.listDocuments("API")).extracting(QaDocumentInfo::name).containsExactly("api-uam", "api-wallet");
        assertThat(service.listDocuments("QA")).extracting(QaDocumentInfo::name).containsExactly("plan");
        assertThat(service.listDocuments(" ")).hasSize(3);
        assertThatThrownBy(() -> service.listDocuments("OTHER")).isInstanceOf(QaValidationException.class);
    }

    @Test
    void replacingADocumentKeepsOneAndCanChangeItsCategory() {
        service.saveDocument("api-wallet", "v1", "# 1", "API", "wallet");
        clock.advance(Duration.ofMinutes(1));
        service.saveDocument("api-wallet", "v2", "# 2", "API", "wallet");
        assertThat(documents.store).hasSize(1);
        assertThat(service.getDocument("api-wallet").title()).isEqualTo("v2");
    }

    @Test
    void deleteRemovesADocumentAndAMissingOneIsNotFound() {
        service.saveDocument("api-wallet", "t", "x", "API", "wallet");
        service.deleteDocument("api-wallet");
        assertThat(documents.store).isEmpty();
        assertThatThrownBy(() -> service.deleteDocument("api-wallet")).isInstanceOf(QaDocumentNotFoundException.class)
                .hasMessage("QA document not found");
        assertThatThrownBy(() -> service.getDocument("api-wallet")).isInstanceOf(QaDocumentNotFoundException.class);
    }

    // ---- evidence ----

    private static QaEvidence screen(String id) {
        return new QaEvidence(id, "SCREEN", "Screenshot");
    }

    private static ScenarioCommand scenario(String name, String status, List<QaEvidence> evidence) {
        return new ScenarioCommand("screens.feature", name, List.of("@wallet", "@regression"), null, status, 5L,
                "FAILED".equals(status) ? "boom" : null, null, null, null, null, null, null, evidence);
    }

    private QaRunSummary record(int build, Instant at, ScenarioCommand... scenarios) {
        return service.record(new QaRunCommand("qa", "@regression", "job", build, null, at, 1L, null, "QA_REG_OCT26_R1", "REGRESSION", "UI",
                null, null, null, List.of(scenarios)));
    }

    private static List<String> problems(List<QaEvidence> evidence) {
        try {
            QaRunCommand cmd = new QaRunCommand("qa", null, "job", 1, null, T1, 1L, null, null, null, null, null, null, null,
                    List.of(scenario("n", "PASSED", evidence)));
            com.railcab.config.qa.domain.QaRunValidator.validate(cmd);
            return List.of();
        } catch (QaValidationException e) {
            return e.getProblems();
        }
    }

    @Test
    void goodEvidenceIsAccepted() {
        assertThat(problems(null)).isEmpty();
        assertThat(problems(List.of())).isEmpty();
        assertThat(problems(List.of(screen("doc-1"), new QaEvidence("A1b2-C3", "FAILURE", null), new QaEvidence("x".repeat(100), "SCREEN", "n".repeat(100)))))
                .isEmpty();
    }

    @Test
    void moreThanThreePerScenarioIsRefused() {
        assertThat(problems(List.of(screen("a"), screen("b"), screen("c"), screen("d")))).containsExactly("scenarios[0].evidence: at most 3 entries");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "has space", "under_score", "dot.dot", "slash/slash", "é"})
    void aBadDocumentIdIsRefused(String id) {
        assertThat(problems(List.of(new QaEvidence(id, "SCREEN", null)))).as(id).anyMatch(p -> p.contains("evidence[0].documentId"));
    }

    @Test
    void aDocumentIdOverOneHundredCharactersIsRefused() {
        assertThat(problems(List.of(new QaEvidence("x".repeat(101), "SCREEN", null)))).anyMatch(p -> p.contains("evidence[0].documentId"));
    }

    @Test
    void theKindAndNameAreChecked() {
        assertThat(problems(List.of(new QaEvidence(null, "SCREEN", null)))).anyMatch(p -> p.contains("documentId"));
        assertThat(problems(List.of(new QaEvidence("a", "VIDEO", null)))).anyMatch(p -> p.contains("evidence[0].kind"));
        assertThat(problems(List.of(new QaEvidence("a", null, null)))).anyMatch(p -> p.contains("evidence[0].kind"));
        assertThat(problems(List.of(new QaEvidence("a", "screen", null)))).anyMatch(p -> p.contains("evidence[0].kind"));
        assertThat(problems(List.of(new QaEvidence("a", "SCREEN", "n".repeat(101))))).anyMatch(p -> p.contains("evidence[0].name"));
        assertThat(problems(java.util.Collections.singletonList(null))).containsExactly("scenarios[0].evidence[0]: must be an object");
    }

    @Test
    void sixHundredEvidenceEntriesInOneRunAreTheLimit() {
        List<ScenarioCommand> scenarios = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            scenarios.add(scenario("s" + i, "PASSED", List.of(screen("a" + i), screen("b" + i), screen("c" + i))));
        }
        service.record(new QaRunCommand("qa", "@regression", "job", 1, null, T1, 1L, null, "QA_REG_OCT26_R1", "REGRESSION", "UI", null, null, null,
                scenarios));
        scenarios.add(scenario("one too many", "PASSED", List.of(screen("z"))));
        assertThatThrownBy(() -> service.record(new QaRunCommand("qa", "@regression", "job", 2, null, T1, 1L, null, "QA_REG_OCT26_R1", "REGRESSION",
                "UI", null, null, null, scenarios))).isInstanceOfSatisfying(QaValidationException.class,
                        e -> assertThat(e.getProblems()).containsExactly("scenarios: at most 600 evidence entries in one run"));
    }

    @Test
    void evidenceIsStoredWithTheScenarioAndReturnedByTheRun() {
        QaRunSummary s = record(1, T1, scenario("Opens", "PASSED", List.of(screen("doc-1"))),
                scenario("Fails", "FAILED", List.of(new QaEvidence("doc-2", "FAILURE", "Failure screenshot"))), scenario("Plain", "PASSED", null));
        QaRun stored = service.get(s.id());
        assertThat(stored.scenarios().get(0).evidence()).containsExactly(screen("doc-1"));
        assertThat(stored.scenarios().get(1).evidence()).containsExactly(new QaEvidence("doc-2", "FAILURE", "Failure screenshot"));
        assertThat(stored.scenarios().get(2).evidence()).isEmpty();
    }

    @Test
    void anOldScenarioWithoutEvidenceReadsAsEmpty() {
        QaRunSummary s = record(1, T1);
        runs.save(new QaRun(s, List.of(new QaScenario("f", "n", List.of(), null, "PASSED", 1, null, null, null, null, null, null, null))));
        assertThat(service.get(s.id()).scenarios().get(0).evidence()).isEmpty();
    }

    @Test
    void theResultsOfATestCaseCarryTheirEvidenceNewestFirst() {
        record(1, T1, scenario("Opens", "FAILED", List.of(new QaEvidence("doc-fail", "FAILURE", "Failure screenshot"))));
        record(2, T2, scenario("Opens", "PASSED", List.of(screen("doc-ok"))));
        QaTestCase c = testCases.store.values().iterator().next();
        assertThat(c.history()).extracting(h -> h.evidence().get(0).documentId()).containsExactly("doc-ok", "doc-fail");
        assertThat(c.history().get(1).evidence().get(0).kind()).isEqualTo("FAILURE");
    }

    @Test
    void aRepeatUploadReplacesTheEvidenceOfTheResult() {
        record(1, T1, scenario("Opens", "FAILED", List.of(new QaEvidence("old", "FAILURE", null))));
        record(1, T1, scenario("Opens", "PASSED", List.of(screen("new"))));
        QaTestCase c = testCases.store.values().iterator().next();
        assertThat(c.history()).hasSize(1);
        assertThat(c.history().get(0).evidence()).containsExactly(screen("new"));
    }

    @Test
    void whenExamplesOfAnOutlineFailTheFailureScreenshotIsKept() {
        record(1, T1, scenario("Outline", "PASSED", List.of(screen("first-ok"))),
                scenario("Outline", "FAILED", List.of(new QaEvidence("second-fail", "FAILURE", null))),
                scenario("Outline", "PASSED", List.of(screen("third-ok"))));
        QaTestCase c = testCases.store.values().iterator().next();
        assertThat(c.latestStatus()).isEqualTo("FAILED");
        assertThat(c.history().get(0).evidence()).extracting(QaEvidence::documentId).containsExactly("second-fail");
    }

    @Test
    void examplesWithoutEvidenceFirstTakeTheLaterOnes() {
        record(1, T1, scenario("Outline", "PASSED", null), scenario("Outline", "PASSED", List.of(screen("later"))));
        assertThat(testCases.store.values().iterator().next().history().get(0).evidence()).extracting(QaEvidence::documentId)
                .containsExactly("later");
        testCases.store.clear();
        record(2, T1, scenario("Plain outline", "PASSED", List.of(screen("first"))), scenario("Plain outline", "PASSED", List.of(screen("second"))));
        assertThat(testCases.store.values().iterator().next().history().get(0).evidence()).extracting(QaEvidence::documentId)
                .containsExactly("first");
    }
}
