package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.railcab.config.qa.application.QaStudioCaseValidator;
import com.railcab.config.qa.application.QaStudioQuery;
import com.railcab.config.qa.application.QaStudioDraft;
import com.railcab.config.qa.domain.QaSecretScan;
import com.railcab.config.qa.domain.QaStudioAssertion;
import com.railcab.config.qa.domain.QaValidationException;

/** The rules a studio case must meet; they mirror what the Jenkins runner enforces again. */
class QaStudioCaseValidatorTest {

    private static final QaStudioAssertion STATUS_200 = new QaStudioAssertion("STATUS", null, null, List.of(200));

    private static QaStudioDraft draft() {
        return new QaStudioDraft("Lists users", "Checks the list", "uam", "users", "REGRESSION", true, "QA_ADMIN", "GET", "/api/v1/uam/users",
                Map.of("page", "0"), Map.of("Accept", "application/json"), null, List.of(STATUS_200), null);
    }

    private static QaStudioDraft with(String name, String module, String suite, String auth, String method, String path,
                                      Map<String, String> query, Map<String, String> headers, String body,
                                      List<QaStudioAssertion> assertions) {
        return new QaStudioDraft(name, "d", module, "sub", suite, true, auth, method, path, query, headers, body, assertions, null);
    }

    private static List<String> problems(QaStudioDraft d) {
        try {
            QaStudioCaseValidator.validate(d);
            return List.of();
        } catch (QaValidationException e) {
            return e.getProblems();
        }
    }

    private static List<String> problemsOfPath(String path) {
        return problems(with("Name", "uam", "SMOKE", "NONE", "GET", path, null, null, null, List.of(STATUS_200)));
    }

    private static List<String> problemsOfAssertions(QaStudioAssertion... assertions) {
        return problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, null, null, java.util.Arrays.asList(assertions)));
    }

    // ---- a good case ----

    @Test
    void aGoodCaseIsAccepted() {
        assertThat(problems(draft())).isEmpty();
        assertThat(problems(with("Create user", "uam", "SMOKE", "CUSTOMER_B", "POST", "/api/v1/uam/users", null, null, "{\"name\":\"x\",\"age\":3}",
                List.of(STATUS_200, new QaStudioAssertion("JSON_PATH_EXISTS", "$.responseObject.id", null, null),
                        new QaStudioAssertion("JSON_PATH_EQUALS", "$.responseObject.name", null, "x"),
                        new QaStudioAssertion("JSON_PATH_CONTAINS", "$.message", null, "created"),
                        new QaStudioAssertion("HEADER_CONTAINS", null, "Content-Type", "json"),
                        new QaStudioAssertion("MAX_TIME_MS", null, null, 2000))))).isEmpty();
    }

    @Test
    void nullDraftIsRefused() {
        assertThat(problems(null)).containsExactly("body: must be a JSON object");
    }

    // ---- name, module, enums ----

    @Test
    void nameModuleSuiteAuthAndMethodAreChecked() {
        assertThat(problems(with("ab", "uam", "SMOKE", "NONE", "GET", "/api/x", null, null, null, List.of(STATUS_200)))).anyMatch(p -> p.startsWith("name"));
        assertThat(problems(with("n".repeat(151), "uam", "SMOKE", "NONE", "GET", "/api/x", null, null, null, List.of(STATUS_200))))
                .anyMatch(p -> p.startsWith("name"));
        assertThat(problems(with(null, "uam", "SMOKE", "NONE", "GET", "/api/x", null, null, null, List.of(STATUS_200)))).anyMatch(p -> p.startsWith("name"));
        for (String module : new String[] {"U", "Uam", "uam wallet", "1uam", "x".repeat(41), null}) {
            assertThat(problems(with("Name", module, "SMOKE", "NONE", "GET", "/api/x", null, null, null, List.of(STATUS_200))))
                    .as(String.valueOf(module)).anyMatch(p -> p.startsWith("module"));
        }
        assertThat(problems(with("Name", "customer-service", "SMOKE", "NONE", "GET", "/api/x", null, null, null, List.of(STATUS_200)))).isEmpty();
        assertThat(problems(with("Name", "uam", "OTHER", "NONE", "GET", "/api/x", null, null, null, List.of(STATUS_200)))).anyMatch(p -> p.startsWith("suite"));
        assertThat(problems(with("Name", "uam", null, "NONE", "GET", "/api/x", null, null, null, List.of(STATUS_200)))).anyMatch(p -> p.startsWith("suite"));
        assertThat(problems(with("Name", "uam", "SMOKE", "ADMIN", "GET", "/api/x", null, null, null, List.of(STATUS_200)))).anyMatch(p -> p.startsWith("auth"));
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "HEAD", "/api/x", null, null, null, List.of(STATUS_200)))).anyMatch(p -> p.startsWith("method"));
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", null, "/api/x", null, null, null, List.of(STATUS_200)))).anyMatch(p -> p.startsWith("method"));
    }

    @Test
    void descriptionAndSubModuleHaveLimits() {
        QaStudioDraft longText = new QaStudioDraft("Name", "d".repeat(501), "uam", "s".repeat(101), "SMOKE", true, "NONE", "GET", "/api/x",
                null, null, null, List.of(STATUS_200), null);
        assertThat(problems(longText)).hasSize(2);
        QaStudioDraft atLimit = new QaStudioDraft("Name", "d".repeat(500), "uam", "s".repeat(100), "SMOKE", true, "NONE", "GET", "/api/x",
                null, null, null, List.of(STATUS_200), null);
        assertThat(problems(atLimit)).isEmpty();
    }

    // ---- path ----

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/uam/users", "/api/v1/uam/users/{id}", "/api/x"})
    void aPathUnderApiIsAccepted(String path) {
        assertThat(problemsOfPath(path)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/v1/uam/users", "api/v1/users", "/apix/users", "http://evil.example/api/x", "//evil.example/api/x",
            "/api/../admin", "/api/v1/%2e%2e/admin", "/api/v1/%2E%2E/admin", "/api/v1/a%2Fb", "/api/v1/a%5Cb", "/api/v1/users?x=1",
            "/api/v1/users#top", "/api/v1/a b", "/api/v1/a\tb", "/api/v1\\users", "/api/user@host/x", "/api/x://y"})
    void aPathOutsideApiOrWithTricksIsRefused(String path) {
        assertThat(problemsOfPath(path)).as(path).anyMatch(p -> p.startsWith("path"));
    }

    @Test
    void thePathLengthAndPresenceAreChecked() {
        assertThat(problemsOfPath("/api/" + "p".repeat(295))).isEmpty();
        assertThat(problemsOfPath("/api/" + "p".repeat(296))).anyMatch(p -> p.startsWith("path: at most"));
        assertThat(problemsOfPath(null)).containsExactly("path: required");
        assertThat(problemsOfPath("  ")).containsExactly("path: required");
    }

    // ---- query and headers ----

    @Test
    void queryParametersAreChecked() {
        Map<String, String> many = new LinkedHashMap<>();
        for (int i = 0; i < 21; i++) {
            many.put("p" + i, "v");
        }
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", many, null, null, List.of(STATUS_200)))).containsExactly("query: at most 20 entries");
        Map<String, String> twenty = new LinkedHashMap<>(many);
        twenty.remove("p20");
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", twenty, null, null, List.of(STATUS_200)))).isEmpty();
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", Map.of("bad name", "v"), null, null, List.of(STATUS_200))))
                .anyMatch(p -> p.startsWith("query:"));
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", Map.of("filter[name]", "v"), null, null, List.of(STATUS_200)))).isEmpty();
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", Map.of("q", "v".repeat(501)), null, null, List.of(STATUS_200))))
                .anyMatch(p -> p.startsWith("query[q]"));
        Map<String, String> nullValue = new LinkedHashMap<>();
        nullValue.put("q", null);
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", nullValue, null, null, List.of(STATUS_200)))).anyMatch(p -> p.startsWith("query[q]"));
        Map<String, String> nullName = new LinkedHashMap<>();
        nullName.put(null, "v");
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", nullName, null, null, List.of(STATUS_200)))).anyMatch(p -> p.startsWith("query:"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Authorization", "authorization", "AUTHORIZATION", "Cookie", "Host", "X-Forwarded-For", "x-forwarded-host", "Content-Length",
            "Proxy-Authorization", "Set-Cookie", "X-Rider-Service-Token"})
    void theHeadersThatBelongToTheRunnerAreRefused(String header) {
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, Map.of(header, "x"), null, List.of(STATUS_200))))
                .as(header).anyMatch(p -> p.contains("set by the runner"));
    }

    @Test
    void otherHeadersAreAcceptedUpToTen() {
        Map<String, String> ten = new LinkedHashMap<>();
        for (int i = 0; i < 10; i++) {
            ten.put("X-Test-" + i, "v");
        }
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, ten, null, List.of(STATUS_200)))).isEmpty();
        ten.put("X-Test-10", "v");
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, ten, null, List.of(STATUS_200)))).containsExactly("headers: at most 10 entries");
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, Map.of("Bad Header", "v"), null, List.of(STATUS_200))))
                .anyMatch(p -> p.startsWith("headers:"));
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, Map.of("X-Note", "a\nb"), null, List.of(STATUS_200))))
                .anyMatch(p -> p.startsWith("headers[X-Note]"));
    }

    // ---- secrets ----

    @ParameterizedTest
    @ValueSource(strings = {"Bearer abcdefghijklmnop", "bearer   abcdefghijklmnopqrstu", "Basic dXNlcjpwYXNzd29yZA==",
            "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.abcdefghijk", "-----BEGIN RSA PRIVATE KEY-----"})
    void credentialLookingValuesAreRefused(String value) {
        assertThat(QaSecretScan.looksLikeSecret(value)).isTrue();
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", Map.of("note", value), null, null, List.of(STATUS_200))))
                .anyMatch(p -> p.contains("looks like a secret"));
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, Map.of("X-Note", value), null, List.of(STATUS_200))))
                .anyMatch(p -> p.contains("looks like a secret"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"password", "newPassword", "user_password", "api_key", "X-Api-Key", "apiKey", "accessToken", "refresh-token", "secret",
            "clientSecret", "otp", "PIN", "cvv", "card-number", "cardnumber", "Authorization"})
    void fieldsThatHoldSecretsAreRefusedWhenFilledInButNotWhenEmpty(String name) {
        assertThat(QaSecretScan.secretName(name)).isTrue();
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", Map.of(name, "hunter2"), null, null, List.of(STATUS_200))))
                .as(name).anyMatch(p -> p.contains("looks like a secret"));
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", Map.of(name, ""), null, null, List.of(STATUS_200))))
                .as(name + " empty").noneMatch(p -> p.contains("looks like a secret"));
    }

    @Test
    void ordinaryNamesAndValuesAreNotSecrets() {
        for (String name : new String[] {"page", "pinned", "opinion", "stoken", "name",
                "key", "cardType", "apiVersion"}) {
            assertThat(QaSecretScan.secretName(name)).as(name).isFalse();
        }
        assertThat(QaSecretScan.secretName(null)).isFalse();
        assertThat(QaSecretScan.looksLikeSecret(null)).isFalse();
        assertThat(QaSecretScan.looksLikeSecret("a normal sentence about bearers and basics")).isFalse();
        assertThat(QaSecretScan.looksLikeSecret("application/json")).isFalse();
    }

    // ---- body ----

    @Test
    void aBodyNeedsAMethodThatCarriesOne() {
        for (String method : new String[] {"GET", "DELETE"}) {
            assertThat(problems(with("Name", "uam", "SMOKE", "NONE", method, "/api/x", null, null, "{\"a\":1}", List.of(STATUS_200))))
                    .containsExactly("body: only POST, PUT and PATCH can have a body");
        }
        for (String method : new String[] {"POST", "PUT", "PATCH"}) {
            assertThat(problems(with("Name", "uam", "SMOKE", "NONE", method, "/api/x", null, null, "{\"a\":1}", List.of(STATUS_200)))).isEmpty();
        }
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, null, "", List.of(STATUS_200)))).isEmpty();
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, null, "   ", List.of(STATUS_200)))).isEmpty();
    }

    @Test
    void aBodyMustBeValidJsonUpToSixteenKilobytes() {
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "POST", "/api/x", null, null, "{not json", List.of(STATUS_200))))
                .containsExactly("body: must be valid JSON");
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "POST", "/api/x", null, null, "{\"a\":1} trailing", List.of(STATUS_200))))
                .containsExactly("body: must be valid JSON");
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "POST", "/api/x", null, null, "[1,2,3]", List.of(STATUS_200)))).isEmpty();
        String atLimit = "{\"a\":\"" + "x".repeat(16 * 1024 - 8) + "\"}";
        assertThat(atLimit.getBytes(java.nio.charset.StandardCharsets.UTF_8)).hasSize(16 * 1024);
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "POST", "/api/x", null, null, atLimit, List.of(STATUS_200)))).isEmpty();
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "POST", "/api/x", null, null, atLimit + " ", List.of(STATUS_200))))
                .containsExactly("body: at most 16384 bytes");
        String multiByte = "{\"a\":\"" + "é".repeat(9000) + "\"}";
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "POST", "/api/x", null, null, multiByte, List.of(STATUS_200))))
                .containsExactly("body: at most 16384 bytes");
    }

    @Test
    void secretsInsideTheBodyAreFoundWhereverTheyAre() {
        for (String body : new String[] {"{\"password\":\"hunter2\"}", "{\"user\":{\"newPassword\":\"x\"}}", "{\"items\":[{\"apiKey\":\"abc\"}]}",
                "{\"note\":\"Bearer abcdefghijklmnop\"}", "{\"list\":[\"eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.abcdefghijk\"]}",
                "{\"otp\":123456}", "{\"cardnumber\":\"4111\"}", "{\"password\":true}", "{\"credential\":{\"user\":\"x\"}}",
                "{\"apiKey\":[\"abc\"]}"}) {
            List<String> found = problems(with("Name", "uam", "SMOKE", "NONE", "POST", "/api/x", null, null, body, List.of(STATUS_200)));
            assertThat(found).as(body).hasSize(1);
            assertThat(found.get(0)).startsWith("body: ").contains("looks like a secret").contains("(at $").doesNotContain("hunter2");
        }
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "POST", "/api/x", null, null, "{\"password\":\"\",\"name\":\"x\",\"token\":null,\"secret\":{},\"pin\":[]}",
                List.of(STATUS_200)))).isEmpty();
    }

    // ---- assertions ----

    @Test
    void thereMustBeBetweenOneAndTwentyAssertionsAndOneIsStatus() {
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, null, null, null))).anyMatch(p -> p.startsWith("assertions: at least one"));
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, null, null, List.of()))).anyMatch(p -> p.startsWith("assertions: at least one"));
        assertThat(problemsOfAssertions(new QaStudioAssertion("MAX_TIME_MS", null, null, 100))).containsExactly(
                "assertions: a STATUS check is required (say which status the call must answer with)");
        List<QaStudioAssertion> twenty = new ArrayList<>();
        twenty.add(STATUS_200);
        for (int i = 1; i < 20; i++) {
            twenty.add(new QaStudioAssertion("MAX_TIME_MS", null, null, 100));
        }
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, null, null, twenty))).isEmpty();
        twenty.add(new QaStudioAssertion("MAX_TIME_MS", null, null, 100));
        assertThat(problems(with("Name", "uam", "SMOKE", "NONE", "GET", "/api/x", null, null, null, twenty))).containsExactly("assertions: at most 20");
    }

    @Test
    void anAssertionTypeMustBeKnown() {
        assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion("BODY_EQUALS", null, null, "x"))).anyMatch(p -> p.startsWith("assertions[1].type"));
        assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion(null, null, null, "x"))).anyMatch(p -> p.startsWith("assertions[1].type"));
        assertThat(problemsOfAssertions(STATUS_200, null)).anyMatch(p -> p.startsWith("assertions[1].type"));
    }

    @Test
    void statusNeedsOneToFiveCodesBetween100And599() {
        assertThat(problemsOfAssertions(new QaStudioAssertion("STATUS", null, null, List.of(200, 201, 202, 204, 404)))).isEmpty();
        for (Object bad : new Object[] {List.of(), List.of(200, 201, 202, 204, 404, 500), List.of(99), List.of(600), 200, "200", List.of("200"), null,
                List.of(200.5)}) {
            assertThat(problemsOfAssertions(new QaStudioAssertion("STATUS", null, null, bad))).as(String.valueOf(bad))
                    .anyMatch(p -> p.startsWith("assertions[0].expected"));
        }
    }

    @Test
    void maxTimeNeedsAWholeNumberOfMillisecondsFromOneToSixtyThousand() {
        assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion("MAX_TIME_MS", null, null, 1))).isEmpty();
        assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion("MAX_TIME_MS", null, null, 60000))).isEmpty();
        assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion("MAX_TIME_MS", null, null, 5000L))).isEmpty();
        for (Object bad : new Object[] {0, 60001, -5, 1.5, "100", List.of(100), null}) {
            assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion("MAX_TIME_MS", null, null, bad))).as(String.valueOf(bad))
                    .anyMatch(p -> p.startsWith("assertions[1].expected"));
        }
    }

    @Test
    void jsonPathAssertionsNeedAPathStartingWithDollar() {
        assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion("JSON_PATH_EXISTS", "$", null, null))).isEmpty();
        for (String type : new String[] {"JSON_PATH_EXISTS", "JSON_PATH_EQUALS", "JSON_PATH_CONTAINS"}) {
            for (String path : new String[] {null, "", "responseObject.id", "x$", "$" + "a".repeat(200), "$.a\nb"}) {
                assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion(type, path, null, "x"))).as(type + " " + path)
                        .anyMatch(p -> p.startsWith("assertions[1].path"));
            }
        }
        assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion("JSON_PATH_EXISTS", "$" + "a".repeat(199), null, null))).isEmpty();
    }

    @Test
    void equalsContainsAndHeaderNeedText() {
        for (String type : new String[] {"JSON_PATH_EQUALS", "JSON_PATH_CONTAINS"}) {
            assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion(type, "$.a", null, "ok"))).isEmpty();
            for (Object bad : new Object[] {null, "", 5, List.of("a"), "x".repeat(501), "Bearer abcdefghijklmnop"}) {
                assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion(type, "$.a", null, bad))).as(type + " " + bad)
                        .anyMatch(p -> p.startsWith("assertions[1].expected"));
            }
        }
        assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion("HEADER_CONTAINS", null, "X-Total", "5"))).isEmpty();
        assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion("HEADER_CONTAINS", null, null, "5"))).anyMatch(p -> p.startsWith("assertions[1].name"));
        assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion("HEADER_CONTAINS", null, "Bad Name", "5"))).anyMatch(p -> p.startsWith("assertions[1].name"));
        assertThat(problemsOfAssertions(STATUS_200, new QaStudioAssertion("HEADER_CONTAINS", null, "X-Total", null))).anyMatch(p -> p.startsWith("assertions[1].expected"));
    }

    @Test
    void everyProblemIsReportedTogetherUpToTwenty() {
        QaStudioDraft bad = new QaStudioDraft("x", "d".repeat(600), "BAD", "s".repeat(200), "NO", true, "NO", "NO", "nope", null, null, null, null, null);
        assertThatThrownBy(() -> QaStudioCaseValidator.validate(bad)).isInstanceOfSatisfying(QaValidationException.class,
                e -> assertThat(e.getProblems()).hasSizeGreaterThanOrEqualTo(8).hasSizeLessThanOrEqualTo(20));
        List<QaStudioAssertion> many = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            many.add(new QaStudioAssertion("NOPE", null, null, null));
        }
        assertThatThrownBy(() -> QaStudioCaseValidator.validate(with("x", "BAD", "NO", "NO", "NO", "nope", Map.of("a b", "v"), Map.of("Host", "h"),
                "{", many))).isInstanceOfSatisfying(QaValidationException.class, e -> assertThat(e.getProblems()).hasSize(20));
    }

    // ---- list filters ----

    @Test
    void theListFiltersAreCheckedAndNormalised() {
        assertThat(QaStudioQuery.of(" uam ", " ", "SMOKE", "TRUE", " q ")).satisfies(f -> {
            assertThat(f.module()).isEqualTo("uam");
            assertThat(f.subModule()).isNull();
            assertThat(f.suite()).isEqualTo("SMOKE");
            assertThat(f.enabled()).isTrue();
            assertThat(f.q()).isEqualTo("q");
        });
        assertThat(QaStudioQuery.of(null, null, null, "false", null).enabled()).isFalse();
        assertThat(QaStudioQuery.of(null, null, null, "", null).enabled()).isNull();
        assertThatThrownBy(() -> QaStudioQuery.of(null, null, "FAST", "maybe", "q".repeat(101))).isInstanceOfSatisfying(QaValidationException.class,
                e -> assertThat(e.getProblems()).hasSize(3));
    }
}
