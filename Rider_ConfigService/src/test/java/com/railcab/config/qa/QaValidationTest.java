package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.railcab.config.qa.adapter.out.QaScenarioMapper;
import com.railcab.config.qa.domain.QaDocument;
import com.railcab.config.qa.domain.QaRunCalculator;
import com.railcab.config.qa.domain.QaRunCommand;
import com.railcab.config.qa.domain.QaRunCommand.ScenarioCommand;
import com.railcab.config.qa.domain.QaRunValidator;
import com.railcab.config.qa.domain.QaScenario;
import com.railcab.config.qa.domain.QaValidationException;

/** Unit tests of the validation rules, the status rule and the scenario storage mapping (no Spring). */
class QaValidationTest {

    private static List<String> problems(QaRunCommand cmd) {
        try {
            QaRunValidator.validate(cmd);
            return List.of();
        } catch (QaValidationException ex) {
            return ex.getProblems();
        }
    }

    private static QaRunCommand with(String env, String tags, String job, Integer build, String url, Long duration,
                                     String docId, List<ScenarioCommand> scenarios) {
        return new QaRunCommand(env, tags, job, build, url, QaTestData.STARTED, duration, docId, null, null, null, null, null, null, scenarios);
    }

    private static QaRunCommand withScenario(ScenarioCommand s) {
        return with("qa", null, "job", 1, null, 0L, null, java.util.Collections.singletonList(s));
    }

    @Test
    void aValidUploadIsAccepted() {
        assertThatCode(() -> QaRunValidator.validate(QaTestData.valid())).doesNotThrowAnyException();
        assertThat(problems(with("live", null, "job", 1, null, 0L, null, List.of()))).isEmpty();
    }

    @Test
    void nullBodyIsRejected() {
        assertThat(problems(null)).containsExactly("body: must be a JSON object");
    }

    @Test
    void topLevelFieldsAreChecked() {
        assertThat(problems(with("prod", null, "job", 1, null, 0L, null, List.of()))).anyMatch(p -> p.startsWith("environment"));
        assertThat(problems(with(null, null, "job", 1, null, 0L, null, List.of()))).anyMatch(p -> p.startsWith("environment"));
        assertThat(problems(with("qa", "x".repeat(501), "job", 1, null, 0L, null, List.of()))).anyMatch(p -> p.startsWith("tags"));
        assertThat(problems(with("qa", null, " ", 1, null, 0L, null, List.of()))).anyMatch(p -> p.startsWith("jenkinsJob: required"));
        assertThat(problems(with("qa", null, "j".repeat(201), 1, null, 0L, null, List.of()))).anyMatch(p -> p.startsWith("jenkinsJob: at most"));
        assertThat(problems(with("qa", null, "job", 0, null, 0L, null, List.of()))).anyMatch(p -> p.startsWith("jenkinsBuildNumber"));
        assertThat(problems(with("qa", null, "job", null, null, 0L, null, List.of()))).anyMatch(p -> p.startsWith("jenkinsBuildNumber"));
        assertThat(problems(with("qa", null, "job", 1, "u".repeat(501), 0L, null, List.of()))).anyMatch(p -> p.startsWith("jenkinsUrl"));
        assertThat(problems(with("qa", null, "job", 1, null, -1L, null, List.of()))).anyMatch(p -> p.startsWith("durationMs"));
        assertThat(problems(with("qa", null, "job", 1, null, null, null, List.of()))).anyMatch(p -> p.startsWith("durationMs"));
        assertThat(problems(with("qa", null, "job", 1, null, 0L, "d".repeat(101), List.of()))).anyMatch(p -> p.startsWith("documentId"));
        assertThat(problems(new QaRunCommand("qa", null, "job", 1, null, null, 0L, null, null, null, null, null, null, null, List.of())))
                .anyMatch(p -> p.startsWith("startedAt"));
        assertThat(problems(with("qa", null, "job", 1, null, 0L, null, null))).anyMatch(p -> p.startsWith("scenarios"));
    }

    @Test
    void scenarioFieldsAreChecked() {
        assertThat(problems(withScenario(null))).contains("scenarios[0]: must be an object");
        assertThat(problems(withScenario(new ScenarioCommand("", "n", null, null, "PASSED", 1L, null, null, null, null, null, null, null, null))))
                .contains("scenarios[0].feature: required");
        assertThat(problems(withScenario(new ScenarioCommand("f", null, null, null, "PASSED", 1L, null, null, null, null, null, null, null, null))))
                .contains("scenarios[0].name: required");
        assertThat(problems(withScenario(new ScenarioCommand("f", "n".repeat(501), null, null, "PASSED", 1L, null, null, null, null, null, null, null, null))))
                .anyMatch(p -> p.startsWith("scenarios[0].name: at most"));
        assertThat(problems(withScenario(new ScenarioCommand("f", "n", null, "p".repeat(51), "PASSED", 1L, null, null, null, null, null, null, null, null))))
                .anyMatch(p -> p.startsWith("scenarios[0].pilotId"));
        assertThat(problems(withScenario(new ScenarioCommand("f", "n", null, null, "BROKEN", 1L, null, null, null, null, null, null, null, null))))
                .anyMatch(p -> p.startsWith("scenarios[0].status"));
        assertThat(problems(withScenario(new ScenarioCommand("f", "n", null, null, null, 1L, null, null, null, null, null, null, null, null))))
                .anyMatch(p -> p.startsWith("scenarios[0].status"));
        assertThat(problems(withScenario(new ScenarioCommand("f", "n", null, null, "PASSED", -5L, null, null, null, null, null, null, null, null))))
                .anyMatch(p -> p.startsWith("scenarios[0].durationMs"));
        assertThat(problems(withScenario(new ScenarioCommand("f", "n", List.of("a".repeat(101)), null, "PASSED", 1L, null, null, null, null, null, null, null, null))))
                .anyMatch(p -> p.startsWith("scenarios[0].tags"));
        assertThat(problems(withScenario(new ScenarioCommand("f", "n", java.util.Collections.singletonList(null), null, "PASSED", 1L, null, null, null, null, null, null, null, null))))
                .anyMatch(p -> p.startsWith("scenarios[0].tags"));
        assertThat(problems(withScenario(new ScenarioCommand("f", "n", java.util.Collections.nCopies(51, "t"), null, "PASSED", 1L, null, null, null, null, null, null, null, null))))
                .anyMatch(p -> p.startsWith("scenarios[0].tags: at most"));
    }

    @Test
    void moreThanFiveThousandScenariosAreRejectedAndExactlyFiveThousandAccepted() {
        List<ScenarioCommand> many = new ArrayList<>();
        for (int i = 0; i < 5000; i++) {
            many.add(QaTestData.scenario("PASSED"));
        }
        assertThat(problems(with("qa", null, "job", 1, null, 0L, null, many))).isEmpty();
        many.add(QaTestData.scenario("PASSED"));
        assertThat(problems(with("qa", null, "job", 1, null, 0L, null, many))).containsExactly("scenarios: at most 5000 entries");
    }

    @Test
    void problemsAreBoundedAtTwenty() {
        List<ScenarioCommand> bad = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            bad.add(new ScenarioCommand(null, null, null, null, null, null, null, null, null, null, null, null, null, null));
        }
        assertThat(problems(with("qa", null, "job", 1, null, 0L, null, bad))).hasSize(20);
    }

    @ParameterizedTest
    @ValueSource(strings = {"plan", "pilot-script-1", "a", "0-9"})
    void goodDocumentNamesPass(String name) {
        assertThatCode(() -> QaRunValidator.validateDocument(name, "Title", "# md")).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Plan", "a b", "a_b", "../x", "a/b", "é"})
    void badDocumentNamesFail(String name) {
        assertThatThrownBy(() -> QaRunValidator.validateDocument(name, "Title", "x"))
                .isInstanceOf(QaValidationException.class)
                .satisfies(e -> assertThat(((QaValidationException) e).getProblems()).anyMatch(p -> p.startsWith("name")));
    }

    @Test
    void documentNameLongerThanSixtyFourFails() {
        assertThatCode(() -> QaRunValidator.validateDocument("a".repeat(64), "T", "x")).doesNotThrowAnyException();
        assertThatThrownBy(() -> QaRunValidator.validateDocument("a".repeat(65), "T", "x")).isInstanceOf(QaValidationException.class);
    }

    @Test
    void documentTitleAndMarkdownAreChecked() {
        assertThatThrownBy(() -> QaRunValidator.validateDocument("p", " ", "x")).isInstanceOf(QaValidationException.class);
        assertThatThrownBy(() -> QaRunValidator.validateDocument("p", "t".repeat(201), "x")).isInstanceOf(QaValidationException.class);
        assertThatThrownBy(() -> QaRunValidator.validateDocument("p", "t", null))
                .satisfies(e -> assertThat(((QaValidationException) e).getProblems()).containsExactly("markdown: required"));
        assertThatCode(() -> QaRunValidator.validateDocument("p", "t", "")).doesNotThrowAnyException();
        assertThatCode(() -> QaRunValidator.validateDocument("p", "t", "x".repeat(512 * 1024))).doesNotThrowAnyException();
        assertThatThrownBy(() -> QaRunValidator.validateDocument("p", "t", "x".repeat(512 * 1024 + 1)))
                .satisfies(e -> assertThat(((QaValidationException) e).getProblems().get(0)).startsWith("markdown: larger than"));
        // multi-byte characters count by bytes, not by characters
        assertThatThrownBy(() -> QaRunValidator.validateDocument("p", "t", "é".repeat(300 * 1024)))
                .isInstanceOf(QaValidationException.class);
    }

    @Test
    void documentSizeIsCountedInUtf8Bytes() {
        assertThat(new QaDocument("a", "t", "é", QaTestData.STARTED).sizeBytes()).isEqualTo(2);
    }

    private static QaScenario sc(String status) {
        return new QaScenario("f", "n", List.of(), null, status, 1, null, null, null, null, null, null, null);
    }

    @Test
    void statusRule() {
        assertThat(QaRunCalculator.compute(List.of(sc("PASSED"), sc("FAILED"), sc("SKIPPED"))).status()).isEqualTo("FAILED");
        assertThat(QaRunCalculator.compute(List.of(sc("FAILED"))).status()).isEqualTo("FAILED");
        assertThat(QaRunCalculator.compute(List.of(sc("SKIPPED"), sc("SKIPPED"))).status()).isEqualTo("UNSTABLE");
        assertThat(QaRunCalculator.compute(List.of(sc("PASSED"), sc("SKIPPED"))).status()).isEqualTo("PASSED");
        assertThat(QaRunCalculator.compute(List.of(sc("PASSED"))).status()).isEqualTo("PASSED");
        assertThat(QaRunCalculator.compute(List.of()).status()).isEqualTo("PASSED");
    }

    @Test
    void countsAreRecomputedFromScenarios() {
        QaRunCalculator.Result r = QaRunCalculator.compute(List.of(sc("PASSED"), sc("PASSED"), sc("FAILED"), sc("SKIPPED")));
        assertThat(r.total()).isEqualTo(4);
        assertThat(r.passed()).isEqualTo(2);
        assertThat(r.failed()).isEqualTo(1);
        assertThat(r.skipped()).isEqualTo(1);
    }

    @Test
    void scenarioMapperRoundTripsAndToleratesGaps() {
        QaScenario s = new QaScenario("f", "n", List.of("@a"), "A1", "FAILED", 9, "msg", null, null, null, null, null, null);
        assertThat(QaScenarioMapper.fromMaps(QaScenarioMapper.toMaps(List.of(s)))).containsExactly(s);
        assertThat(QaScenarioMapper.fromMaps(null)).isEmpty();
        QaScenario sparse = QaScenarioMapper.fromMaps(List.of(Map.<String, Object>of("feature", "f"))).get(0);
        assertThat(sparse.tags()).isEmpty();
        assertThat(sparse.durationMs()).isZero();
    }
}
