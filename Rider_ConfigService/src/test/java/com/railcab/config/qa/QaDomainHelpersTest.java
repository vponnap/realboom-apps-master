package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.railcab.config.qa.domain.QaConstants;
import com.railcab.config.qa.domain.QaFailureClassifier;
import com.railcab.config.qa.domain.QaReleaseNames;
import com.railcab.config.qa.domain.QaScenario;
import com.railcab.config.qa.domain.QaScenarioKeys;
import com.railcab.config.qa.domain.QaSuites;
import com.railcab.config.qa.domain.QaTagExpressions;
import com.railcab.config.qa.domain.QaTestSetValidator;
import com.railcab.config.qa.domain.QaValidationException;

/** The small pure helpers of the QA dashboard. */
class QaDomainHelpersTest {

    // ---- failure classifier ----

    static Stream<Arguments> failures() {
        return Stream.of(
                Arguments.of("java.net.ConnectException: Connection refused", "ENVIRONMENT"),
                Arguments.of("org.openqa.selenium.WebDriverException: tab crashed", "ENVIRONMENT"),
                Arguments.of("HTTP 502 Bad Gateway from the gateway", "ENVIRONMENT"),
                Arguments.of("NoSuchElementException: Unable to locate element", "ELEMENT_NOT_FOUND"),
                Arguments.of("stale element reference", "ELEMENT_NOT_FOUND"),
                Arguments.of("TimeoutException: Expected condition failed after 20 seconds", "TIMEOUT"),
                Arguments.of("Request timed out", "TIMEOUT"),
                Arguments.of("/today (Today): browser console - ChunkLoadError: Loading chunk 3 failed", "SCRIPT_ERROR"),
                Arguments.of("Uncaught TypeError in main.js", "SCRIPT_ERROR"),
                Arguments.of("java.lang.AssertionError: expected 200 but was 403", "ASSERTION"),
                Arguments.of("something odd happened", "OTHER"));
    }

    @ParameterizedTest
    @MethodSource("failures")
    void failureMessagesAreSortedIntoCategories(String message, String category) {
        assertThat(QaFailureClassifier.classify(message)).isEqualTo(category);
    }

    @Test
    void noMessageMeansNoCategory() {
        assertThat(QaFailureClassifier.classify(null)).isNull();
        assertThat(QaFailureClassifier.classify("   ")).isNull();
    }

    @Test
    void theMoreSpecificCauseWinsOverTheGeneralOne() {
        // a connect timeout is the environment, not a slow screen
        assertThat(QaFailureClassifier.classify("connect timed out")).isEqualTo("ENVIRONMENT");
        // a timeout waiting for an element that never came is a timeout only when it says so
        assertThat(QaFailureClassifier.classify("no such element after timeout")).isEqualTo("ELEMENT_NOT_FOUND");
    }

    // ---- release names ----

    @Test
    void releaseNameIsEnvironmentSuiteDayAndRound() {
        Instant day = Instant.parse("2026-10-26T23:59:00Z");
        assertThat(QaReleaseNames.build("qa", "REGRESSION", day, 2)).isEqualTo("QA_REG_OCT26_R2");
        assertThat(QaReleaseNames.build("uat", "SMOKE", day, 1)).isEqualTo("UAT_SMOKE_OCT26_R1");
        assertThat(QaReleaseNames.build("dev", "OTHER", Instant.parse("2026-01-03T00:00:00Z"), 11)).isEqualTo("DEV_CUSTOM_JAN03_R11");
        assertThat(QaReleaseNames.build("qa", "REGRESSION", day, 0)).endsWith("_R1");
    }

    @Test
    void theDayIsTheUtcDay() {
        Instant late = Instant.parse("2026-10-26T23:30:00Z");
        assertThat(QaReleaseNames.dayStart(late)).isEqualTo(Instant.parse("2026-10-26T00:00:00Z"));
        assertThat(QaReleaseNames.dayEnd(late)).isEqualTo(Instant.parse("2026-10-27T00:00:00Z"));
        assertThat(QaReleaseNames.suiteCode("SMOKE")).isEqualTo("SMOKE");
        assertThat(QaReleaseNames.suiteCode(null)).isEqualTo("CUSTOM");
    }

    // ---- tag expressions ----

    @ParameterizedTest
    @ValueSource(strings = {"@smoke", "@regression and not @slow", "(@uam or @wallet) and @readonly", "@screen-wallet.agent_load",
            "@ROU_RW_036", "@a-b:c"})
    void goodTagExpressionsAreAccepted(String expression) {
        assertThat(QaTagExpressions.isValid(expression)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "smoke", "@smoke; rm -rf /", "@a && @b", "(@a", "@a)", "@", "@ and @b", "@a`x`", "@a$(x)",
            "@a\nb"})
    void badTagExpressionsAreRefused(String expression) {
        assertThat(QaTagExpressions.isValid(expression)).isFalse();
    }

    @Test
    void tagExpressionLengthAndNullAreChecked() {
        assertThat(QaTagExpressions.isValid(null)).isFalse();
        assertThat(QaTagExpressions.isValid("@a ".repeat(100))).isTrue();
        assertThat(QaTagExpressions.isValid("@a ".repeat(160))).isFalse();
    }

    // ---- suites ----

    @Test
    void runSuiteComesFromTheTagFilter() {
        assertThat(QaSuites.ofRun("@smoke")).isEqualTo("SMOKE");
        assertThat(QaSuites.ofRun("@regression and not @slow")).isEqualTo("REGRESSION");
        assertThat(QaSuites.ofRun("@smoke or @regression")).isEqualTo("SMOKE");
        assertThat(QaSuites.ofRun("@A10")).isEqualTo("OTHER");
        assertThat(QaSuites.ofRun(null)).isEqualTo("OTHER");
    }

    @Test
    void scenarioSuitesFollowItsTags() {
        assertThat(QaSuites.ofScenario(List.of("@regression", "@smoke"))).containsExactly("REGRESSION", "SMOKE");
        assertThat(QaSuites.ofScenario(List.of("@Smoke"))).containsExactly("SMOKE");
        assertThat(QaSuites.ofScenario(List.of("@A10"))).containsExactly("OTHER");
        assertThat(QaSuites.ofScenario(null)).containsExactly("OTHER");
    }

    // ---- scenario keys ----

    private static QaScenario scenario(String feature, String name, List<String> tags, String app, String testKey) {
        return new QaScenario(feature, name, tags, null, "PASSED", 1, null, null, testKey, app, null, null, null);
    }

    @Test
    void aScreenTestKeyIsAppAndScreenKey() {
        QaScenario s = QaScenarioKeys.complete(scenario("screens-riderweb.feature", "Screen wallet.agent_load (/wallet/agent/load) opens",
                List.of("@ROU_RW_007", "@riderweb", "@wallet", "@screen-wallet.agent_load", "@regression"), "riderweb", null));
        assertThat(s.testKey()).isEqualTo("riderweb:wallet.agent_load");
        assertThat(s.module()).isEqualTo("wallet");
        assertThat(s.subModule()).isEqualTo("wallet.agent_load");
    }

    @Test
    void anApiTestKeyIsAreaFeatureAndNameSlug() {
        QaScenario s = QaScenarioKeys.complete(scenario("features/uam/login.feature", "Login is rejected when the password is invalid!",
                List.of("@uam", "@smoke"), null, null));
        assertThat(s.testKey()).isEqualTo("uam:login:login-is-rejected-when-the-password-is-invalid");
        assertThat(s.module()).isEqualTo("uam");
        assertThat(s.subModule()).isEqualTo("login");
    }

    @Test
    void aScreenWithoutAnAppFallsBackToTheApiForm() {
        QaScenario s = QaScenarioKeys.complete(scenario("x.feature", "Screen", List.of("@screen-a.b"), null, null));
        assertThat(s.testKey()).isEqualTo("general:x:screen");
        assertThat(s.subModule()).isEqualTo("a.b");
    }

    @Test
    void givenKeysAreKeptAndLongOnesAreCut() {
        QaScenario given = new QaScenario("f.feature", "n", List.of("@wallet"), null, "PASSED", 1, null, "ROU_RW_001",
                "my:key", "riderweb", "custom", "sub", null);
        assertThat(QaScenarioKeys.complete(given)).isEqualTo(given);
        QaScenario longKey = QaScenarioKeys.complete(scenario("f.feature", "n", List.of(), null, "k".repeat(400)));
        assertThat(longKey.testKey()).hasSize(QaConstants.MAX_TEST_KEY_LENGTH);
    }

    @Test
    void nullTagsAndBlankFeatureAreTolerated() {
        QaScenario s = QaScenarioKeys.complete(new QaScenario(" ", "", null, null, "PASSED", 1, null, null, null, null, null, null, null));
        assertThat(s.tags()).isEmpty();
        assertThat(s.testKey()).isEqualTo("general:unknown:scenario");
    }

    @Test
    void slugAndFeatureBase() {
        assertThat(QaScenarioKeys.slug("  Hello, World!! ")).isEqualTo("hello-world");
        assertThat(QaScenarioKeys.slug(null)).isEqualTo("scenario");
        assertThat(QaScenarioKeys.slug("a".repeat(150))).hasSize(100);
        assertThat(QaScenarioKeys.featureBase("a\\b\\c.feature")).isEqualTo("c");
        assertThat(QaScenarioKeys.featureBase("plain")).isEqualTo("plain");
        assertThat(QaScenarioKeys.moduleOf(List.of("@UAM"))).isEqualTo("uam");
        assertThat(QaScenarioKeys.screenKeyOf(List.of("@screen-"))).isEmpty();
    }

    @Test
    void scenarioMapperKeepsTheNewFields() {
        QaScenario s = new QaScenario("f", "n", List.of("@a"), "A1", "FAILED", 9, "msg", "ROU_RW_001", "riderweb:a.b", "riderweb",
                "wallet", "a.b", null);
        assertThat(com.railcab.config.qa.adapter.out.QaScenarioMapper.fromMaps(
                com.railcab.config.qa.adapter.out.QaScenarioMapper.toMaps(List.of(s)))).containsExactly(s);
        QaScenario old = com.railcab.config.qa.adapter.out.QaScenarioMapper.fromMaps(List.of(Map.<String, Object>of("feature", "f"))).get(0);
        assertThat(old.testKey()).isNull();
        assertThat(old.module()).isNull();
        assertThat(old.evidence()).isEmpty();
    }

    @Test
    void evidenceRoundTripsThroughTheScenarioAndHistoryMappers() {
        var evidence = List.of(new com.railcab.config.qa.domain.QaEvidence("doc-1", "SCREEN", "Screenshot"),
                new com.railcab.config.qa.domain.QaEvidence("doc-2", "FAILURE", null));
        QaScenario s = new QaScenario("f", "n", List.of(), null, "FAILED", 1, "x", null, "k", null, "m", "s", evidence);
        assertThat(com.railcab.config.qa.adapter.out.QaScenarioMapper.fromMaps(com.railcab.config.qa.adapter.out.QaScenarioMapper.toMaps(List.of(s))))
                .containsExactly(s);
        var result = new com.railcab.config.qa.domain.QaTestCaseResult("run", "R", Instant.parse("2026-10-20T08:00:00Z"), "FAILED", 5, "x", "https://r/1",
                evidence);
        assertThat(com.railcab.config.qa.adapter.out.QaHistoryMapper.fromMaps(com.railcab.config.qa.adapter.out.QaHistoryMapper.toMaps(List.of(result))))
                .containsExactly(result);
        Map<String, Object> oldEntry = new java.util.HashMap<>();
        oldEntry.put("runId", "run");
        oldEntry.put("release", "R");
        oldEntry.put("startedAt", "2026-10-20T08:00:00Z");
        oldEntry.put("status", "PASSED");
        oldEntry.put("durationMs", 5);
        assertThat(com.railcab.config.qa.adapter.out.QaHistoryMapper.fromMaps(List.of(oldEntry)).get(0).evidence()).isEmpty();
        assertThat(com.railcab.config.qa.adapter.out.QaEvidenceMapper.fromStored(null)).isEmpty();
        assertThat(com.railcab.config.qa.adapter.out.QaEvidenceMapper.fromStored("nonsense")).isEmpty();
        assertThat(com.railcab.config.qa.adapter.out.QaEvidenceMapper.fromStored(List.of("not a map", Map.of("documentId", "d", "kind", "SCREEN"))))
                .containsExactly(new com.railcab.config.qa.domain.QaEvidence("d", "SCREEN", null));
    }

    // ---- test set validation ----

    @Test
    void aGoodTestSetPasses() {
        QaTestSetValidator.validate("Wallet smoke", "UI", "SMOKE", "@wallet and @smoke", "text");
        QaTestSetValidator.validate("abc", "API", "OTHER", "@a", null);
    }

    @Test
    void aBadTestSetListsEveryProblem() {
        assertThatThrownBy(() -> QaTestSetValidator.validate("ab", "WEB", "FAST", "rm -rf", "d".repeat(501)))
                .isInstanceOfSatisfying(QaValidationException.class, e -> assertThat(e.getProblems())
                        .hasSize(5)
                        .anyMatch(p -> p.startsWith("name"))
                        .anyMatch(p -> p.startsWith("workspace"))
                        .anyMatch(p -> p.startsWith("suite"))
                        .anyMatch(p -> p.startsWith("tagExpression"))
                        .anyMatch(p -> p.startsWith("description")));
        assertThatThrownBy(() -> QaTestSetValidator.validate(null, null, null, null, null))
                .isInstanceOf(QaValidationException.class);
        assertThatThrownBy(() -> QaTestSetValidator.validate("n".repeat(101), "UI", "SMOKE", "@a", null))
                .isInstanceOf(QaValidationException.class);
    }

    @Test
    void triggerNeverAcceptsLiveOrProduction() {
        QaTestSetValidator.validateTrigger("UI", "SMOKE", "qa", "@smoke");
        for (String env : new String[] {"live", "production", "prod", null}) {
            assertThatThrownBy(() -> QaTestSetValidator.validateTrigger("UI", "SMOKE", env, "@smoke"))
                    .isInstanceOfSatisfying(QaValidationException.class,
                            e -> assertThat(e.getProblems()).anyMatch(p -> p.startsWith("environment")));
        }
        assertThatThrownBy(() -> QaTestSetValidator.validateTrigger("X", "Y", "qa", ""))
                .isInstanceOfSatisfying(QaValidationException.class, e -> assertThat(e.getProblems()).hasSize(3));
    }
}
