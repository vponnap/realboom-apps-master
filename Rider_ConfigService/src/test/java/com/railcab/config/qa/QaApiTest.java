package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.configtest.support.ConfigIntegrationTest;

/**
 * Whole-application HTTP tests of the QA API on the JPA adapter (H2 in PostgreSQL mode, real JWTs): envelope,
 * validation, 404, idempotency, recomputation, paging cap and persistence.
 */
class QaApiTest extends ConfigIntegrationTest {

    private static final String RUNS = "/api/v1/config/qa/runs";
    private static final String DOCS = "/api/v1/config/qa/documents";

    @BeforeEach
    void clean() {
        jdbc.update("delete from config_qa_run");
        jdbc.update("delete from config_qa_document");
    }

    private Reply post(String path, String body) {
        return call("POST", path, Map.of("Authorization", "Bearer " + userToken("jenkins-1")), body);
    }

    private Reply get(String path) {
        return call("GET", path, Map.of("Authorization", "Bearer " + userToken("viewer-1")), null);
    }

    private Reply upload(String env, String job, int build, String... statuses) throws Exception {
        return post(RUNS, json.writeValueAsString(QaTestData.validJson(env, job, build, statuses)));
    }

    private long runCount() {
        return jdbc.queryForObject("select count(*) from config_qa_run", Long.class);
    }

    @Test
    void everyEndpointRequiresAToken() {
        assertThat(anonymous("GET", RUNS).status()).isEqualTo(401);
        assertThat(anonymous("GET", RUNS + "/x").status()).isEqualTo(401);
        assertThat(anonymous("GET", DOCS).status()).isEqualTo(401);
        assertThat(anonymous("GET", DOCS + "/x").status()).isEqualTo(401);
        assertThat(call("POST", RUNS, Map.of(), "{}").status()).isEqualTo(401);
        assertThat(call("POST", DOCS, Map.of(), "{}").status()).isEqualTo(401);
    }

    @Test
    void createReturns201WithComputedSummary() throws Exception {
        Reply r = upload("qa", "qa-e2e", 12, "PASSED", "PASSED", "FAILED", "SKIPPED");
        assertThat(r.status()).isEqualTo(201);
        JsonNode o = r.object();
        assertThat(o.get("id").asText()).hasSize(36);
        assertThat(o.get("status").asText()).isEqualTo("FAILED");
        assertThat(o.get("total").asInt()).isEqualTo(4);
        assertThat(o.get("passed").asInt()).isEqualTo(2);
        assertThat(o.get("failed").asInt()).isEqualTo(1);
        assertThat(o.get("skipped").asInt()).isEqualTo(1);
        assertThat(o.get("environment").asText()).isEqualTo("qa");
        assertThat(o.get("jenkinsBuildNumber").asInt()).isEqualTo(12);
        assertThat(o.get("documentId").asText()).isEqualTo("doc-1");
        assertThat(o.get("createdAt").asText()).startsWith("2026-10-");
        assertThat(o.has("scenarios")).isFalse();
    }

    @Test
    void clientCountsAndStatusAreIgnored() throws Exception {
        Map<String, Object> doc = QaTestData.validJson("qa", "job", 1, "PASSED");
        doc.put("status", "FAILED");
        doc.put("total", 99);
        doc.put("failed", 50);
        Reply r = post(RUNS, json.writeValueAsString(doc));
        assertThat(r.status()).isEqualTo(201);
        assertThat(r.object().get("status").asText()).isEqualTo("PASSED");
        assertThat(r.object().get("total").asInt()).isEqualTo(1);
        assertThat(r.object().get("failed").asInt()).isZero();
    }

    @Test
    void repeatUploadReplacesAndNeverDuplicates() throws Exception {
        String id1 = upload("qa", "job", 3, "FAILED").object().get("id").asText();
        clock.advance(Duration.ofMinutes(2));
        Reply again = upload("qa", "job", 3, "PASSED", "PASSED");
        assertThat(again.status()).isEqualTo(201);
        assertThat(again.object().get("id").asText()).isEqualTo(id1);
        assertThat(runCount()).isEqualTo(1);
        JsonNode detail = get(RUNS + "/" + id1).object();
        assertThat(detail.get("status").asText()).isEqualTo("PASSED");
        assertThat(detail.get("scenarios").size()).isEqualTo(2);

        upload("uat", "job", 3, "PASSED");
        upload("qa", "job", 4, "PASSED");
        assertThat(runCount()).isEqualTo(3);
    }

    @Test
    void detailReturnsScenariosWithTheirFields() throws Exception {
        String id = upload("qa", "job", 1, "FAILED", "PASSED").object().get("id").asText();
        JsonNode d = get(RUNS + "/" + id).object();
        assertThat(d.get("id").asText()).isEqualTo(id);
        assertThat(d.get("jenkinsJob").asText()).isEqualTo("job");
        JsonNode s = d.get("scenarios").get(0);
        assertThat(s.get("feature").asText()).isEqualTo("login.feature");
        assertThat(s.get("name").asText()).isEqualTo("Login FAILED");
        assertThat(s.get("tags").get(0).asText()).isEqualTo("@A10");
        assertThat(s.get("pilotId").asText()).isEqualTo("A10");
        assertThat(s.get("status").asText()).isEqualTo("FAILED");
        assertThat(s.get("durationMs").asLong()).isEqualTo(120);
        assertThat(s.get("failureMessage").asText()).isEqualTo("boom");
        assertThat(d.get("scenarios").get(1).get("failureMessage").isNull()).isTrue();
    }

    @Test
    void longFailureMessageIsTruncatedTo2000() throws Exception {
        Map<String, Object> doc = QaTestData.validJson("qa", "job", 1, "FAILED");
        ((Map<String, Object>) ((java.util.List<?>) doc.get("scenarios")).get(0)).put("failureMessage", "x".repeat(5000));
        String id = post(RUNS, json.writeValueAsString(doc)).object().get("id").asText();
        assertThat(get(RUNS + "/" + id).object().get("scenarios").get(0).get("failureMessage").asText()).hasSize(2000);
    }

    @Test
    void unknownRunIs404WithTheEnvelopeAndNoStackTrace() {
        Reply r = get(RUNS + "/does-not-exist");
        assertThat(r.status()).isEqualTo(404);
        assertThat(r.body().get("success").asBoolean()).isFalse();
        assertThat(r.body().get("message").asText()).isEqualTo("QA run not found");
        assertThat(r.body().toString()).doesNotContain("Exception").doesNotContain("at com.railcab");
    }

    @Test
    void badRunInputIsRejectedWithTheValidationEnvelope() throws Exception {
        Map<String, Object> doc = QaTestData.validJson("prod", "job", 1, "PASSED");
        Reply r = post(RUNS, json.writeValueAsString(doc));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().get("success").asBoolean()).isFalse();
        assertThat(r.body().get("errorCode").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(r.body().get("responseObject").get(0).get("field").asText()).isEqualTo("environment");

        assertThat(post(RUNS, "not json").status()).isEqualTo(400);
        assertThat(post(RUNS, "").status()).isEqualTo(400);
        assertThat(post(RUNS, "null").status()).isEqualTo(400);
        assertThat(post(RUNS, "[1]").status()).isEqualTo(400);
        assertThat(post(RUNS, "{\"startedAt\":\"yesterday\"}").status()).isEqualTo(400);
        assertThat(post(RUNS, "{}").status()).isEqualTo(400);

        Map<String, Object> badStatus = QaTestData.validJson("qa", "job", 1, "WEIRD");
        Reply bs = post(RUNS, json.writeValueAsString(badStatus));
        assertThat(bs.status()).isEqualTo(400);
        assertThat(bs.body().toString()).contains("scenarios[0].status");
        assertThat(runCount()).isZero();
    }

    @Test
    void tooManyScenariosIs400() throws Exception {
        Map<String, Object> doc = QaTestData.validJson("qa", "job", 1);
        java.util.List<Object> many = new java.util.ArrayList<>();
        Map<String, Object> one = Map.of("feature", "f", "name", "n", "status", "PASSED", "durationMs", 1);
        for (int i = 0; i < 5001; i++) {
            many.add(one);
        }
        doc.put("scenarios", many);
        Reply r = post(RUNS, json.writeValueAsString(doc));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().toString()).contains("at most 5000");
        assertThat(runCount()).isZero();
    }

    @Test
    void anOversizedRunBodyIs400() throws Exception {
        Map<String, Object> doc = QaTestData.validJson("qa", "job", 1, "PASSED");
        doc.put("padding", "x".repeat(2 * 1024 * 1024 + 10));
        Reply r = post(RUNS, json.writeValueAsString(doc));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().toString()).contains("larger than");
        assertThat(runCount()).isZero();
    }

    @Test
    void listIsPaginatedNewestFirstCappedAndFilteredByEnvironment() throws Exception {
        for (int i = 1; i <= 55; i++) {
            Map<String, Object> doc = QaTestData.validJson(i % 5 == 0 ? "uat" : "qa", "job", i, "PASSED");
            doc.put("startedAt", java.time.Instant.parse("2026-10-01T00:00:00Z").plusSeconds(i * 60L).toString());
            assertThat(post(RUNS, json.writeValueAsString(doc)).status()).isEqualTo(201);
        }
        JsonNode first = get(RUNS + "?page=0&size=1000").object();
        assertThat(first.get("size").asInt()).isEqualTo(50);
        assertThat(first.get("content").size()).isEqualTo(50);
        assertThat(first.get("totalElements").asInt()).isEqualTo(55);
        assertThat(first.get("totalPages").asInt()).isEqualTo(2);
        assertThat(first.get("content").get(0).get("jenkinsBuildNumber").asInt()).isEqualTo(55);
        assertThat(first.get("content").get(0).has("scenarios")).isFalse();
        assertThat(get(RUNS + "?page=1&size=50").object().get("content").size()).isEqualTo(5);
        assertThat(get(RUNS).object().get("size").asInt()).isEqualTo(20);

        JsonNode uat = get(RUNS + "?environment=uat&size=50").object();
        assertThat(uat.get("totalElements").asInt()).isEqualTo(11);
        assertThat(uat.get("content").get(0).get("environment").asText()).isEqualTo("uat");
        assertThat(get(RUNS + "?environment=live").object().get("empty").asBoolean()).isTrue();
        assertThat(get(RUNS + "?environment=").object().get("totalElements").asInt()).isEqualTo(55);
        assertThat(get(RUNS + "?environment=prod").status()).isEqualTo(400);
        assertThat(get(RUNS + "?size=abc").status()).isEqualTo(400);
    }

    @Test
    void documentCreateReadReplaceAndList() throws Exception {
        Reply created = post(DOCS, "{\"name\":\"qa-plan\",\"title\":\"QA plan\",\"markdown\":\"# Plan\\n\\nhello\"}");
        assertThat(created.status()).isEqualTo(200);
        assertThat(created.object().get("name").asText()).isEqualTo("qa-plan");

        JsonNode read = get(DOCS + "/qa-plan").object();
        assertThat(read.get("title").asText()).isEqualTo("QA plan");
        assertThat(read.get("markdown").asText()).isEqualTo("# Plan\n\nhello");
        assertThat(read.get("updatedAt").asText()).startsWith("2026-");

        clock.advance(Duration.ofMinutes(1));
        post(DOCS, "{\"name\":\"qa-plan\",\"title\":\"QA plan v2\",\"markdown\":\"v2\"}");
        post(DOCS, "{\"name\":\"pilot\",\"title\":\"Pilot script\",\"markdown\":\"é\"}");
        assertThat(jdbc.queryForObject("select count(*) from config_qa_document", Long.class)).isEqualTo(2);
        assertThat(get(DOCS + "/qa-plan").object().get("markdown").asText()).isEqualTo("v2");

        JsonNode list = get(DOCS).object();
        assertThat(list.size()).isEqualTo(2);
        assertThat(list.get(0).get("name").asText()).isEqualTo("pilot");
        assertThat(list.get(0).get("sizeBytes").asInt()).isEqualTo(2);
        assertThat(list.get(0).has("markdown")).isFalse();
        assertThat(list.get(1).get("title").asText()).isEqualTo("QA plan v2");
    }

    @Test
    void unknownDocumentIs404() {
        Reply r = get(DOCS + "/missing");
        assertThat(r.status()).isEqualTo(404);
        assertThat(r.body().get("message").asText()).isEqualTo("QA document not found");
    }

    @Test
    void badDocumentInputIs400() throws Exception {
        assertThat(post(DOCS, "{\"name\":\"Bad Name\",\"title\":\"t\",\"markdown\":\"x\"}").status()).isEqualTo(400);
        assertThat(post(DOCS, "{\"name\":\"ok\",\"title\":\"\",\"markdown\":\"x\"}").status()).isEqualTo(400);
        assertThat(post(DOCS, "{\"name\":\"ok\",\"title\":\"t\"}").status()).isEqualTo(400);
        assertThat(post(DOCS, "garbage").status()).isEqualTo(400);
        String big = json.writeValueAsString(Map.of("name", "ok", "title", "t", "markdown", "x".repeat(512 * 1024 + 1)));
        Reply tooBig = post(DOCS, big);
        assertThat(tooBig.status()).isEqualTo(400);
        assertThat(tooBig.body().toString()).contains("markdown");
        String huge = json.writeValueAsString(Map.of("name", "ok", "title", "t", "markdown", "x".repeat(3 * 1024 * 1024)));
        Reply tooHuge = post(DOCS, huge);
        assertThat(tooHuge.status()).isEqualTo(400);
        assertThat(tooHuge.body().toString()).contains("larger than");
        assertThat(jdbc.queryForObject("select count(*) from config_qa_document", Long.class)).isZero();
        String max = json.writeValueAsString(Map.of("name", "ok", "title", "t", "markdown", "x".repeat(512 * 1024)));
        assertThat(post(DOCS, max).status()).isEqualTo(200);
    }
}
