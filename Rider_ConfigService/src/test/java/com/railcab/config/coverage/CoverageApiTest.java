package com.railcab.config.coverage;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.config.coverage.application.CoverageRunService;
import com.railcab.config.coverage.config.CoverageProperties;
import com.railcab.configtest.support.ConfigIntegrationTest;

/**
 * Whole-application HTTP tests of the coverage API on the JPA adapter (H2 in PostgreSQL mode, real JWTs):
 * envelope, validation, 404, pagination cap, caller identity from the token, and retention against the database.
 */
class CoverageApiTest extends ConfigIntegrationTest {

    private static final String RUNS = "/api/v1/config/coverage/runs";

    @Autowired
    private CoverageRunService service;
    @Autowired
    private CoverageProperties properties;

    @BeforeEach
    void clean() {
        jdbc.update("delete from config_coverage_run");
    }

    private Reply upload(String body) {
        return call("POST", RUNS, Map.of("Authorization", "Bearer " + userToken("uploader-9")), body);
    }

    private Reply get(String path) {
        return call("GET", path, Map.of("Authorization", "Bearer " + userToken("viewer-1")), null);
    }

    private String validJson() throws Exception {
        return json.writeValueAsString(CoverageTestDocuments.valid());
    }

    @Test
    void requiresAToken() {
        assertThat(anonymous("GET", RUNS).status()).isEqualTo(401);
        assertThat(call("POST", RUNS, Map.of(), "{}").status()).isEqualTo(401);
        assertThat(anonymous("GET", RUNS + "/x").status()).isEqualTo(401);
    }

    @Test
    void uploadReturnsRunIdCreatedAtAndSummary() throws Exception {
        Reply r = upload(validJson());
        assertThat(r.status()).isEqualTo(201);
        JsonNode o = r.object();
        assertThat(o.get("runId").asText()).hasSize(36);
        assertThat(o.get("createdAt").asText()).startsWith("2026-10-06T10:00:00");
        assertThat(o.get("summary").get("projectCount").asInt()).isEqualTo(2);
        assertThat(o.get("summary").get("okCount").asInt()).isEqualTo(1);
        assertThat(o.get("summary").get("missingCount").asInt()).isEqualTo(1);
        assertThat(o.get("summary").get("atTargetCount").asInt()).isEqualTo(1);
        assertThat(o.get("summary").get("belowFloorCount").asInt()).isZero();
    }

    @Test
    void uploadedByComesFromTheTokenNeverFromTheBody() throws Exception {
        Map<String, Object> doc = CoverageTestDocuments.valid();
        doc.put("uploadedBy", "evil-user");
        doc.put("createdAt", "1999-01-01T00:00:00Z");
        String runId = upload(json.writeValueAsString(doc)).object().get("runId").asText();
        JsonNode detail = get(RUNS + "/" + runId).object();
        assertThat(detail.get("uploadedBy").asText()).isEqualTo("uploader-9");
        assertThat(detail.get("createdAt").asText()).startsWith("2026-10-06");
        assertThat(jdbc.queryForObject("select uploaded_by from config_coverage_run where run_id = ?", String.class, runId))
                .isEqualTo("uploader-9");
    }

    @Test
    void detailReturnsTheStoredDocumentAndSummaryFields() throws Exception {
        String runId = upload(validJson()).object().get("runId").asText();
        JsonNode d = get(RUNS + "/" + runId).object();
        assertThat(d.get("gitBranch").asText()).isEqualTo("dev");
        assertThat(d.get("gitCommit").asText()).isEqualTo("abc1234");
        assertThat(d.get("document").get("projects").size()).isEqualTo(2);
        assertThat(d.get("document").get("projects").get(0).get("metrics").get("lines").get("pct").asDouble()).isEqualTo(91.0);
        assertThat(d.get("summary").get("projectCount").asInt()).isEqualTo(2);
    }

    @Test
    void unknownRunIs404WithTheEnvelopeAndNoStackTrace() {
        Reply r = get(RUNS + "/does-not-exist");
        assertThat(r.status()).isEqualTo(404);
        assertThat(r.body().get("success").asBoolean()).isFalse();
        assertThat(r.body().get("message").asText()).isEqualTo("Coverage run not found");
        assertThat(r.body().toString()).doesNotContain("Exception").doesNotContain("at com.railcab");
    }

    @Test
    void badInputIsRejectedWithTheValidationEnvelope() throws Exception {
        Map<String, Object> wrongSchema = CoverageTestDocuments.valid();
        wrongSchema.put("schemaVersion", 2);
        Reply r = upload(json.writeValueAsString(wrongSchema));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().get("success").asBoolean()).isFalse();
        assertThat(r.body().get("errorCode").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(r.body().get("responseObject").get(0).get("field").asText()).isEqualTo("schemaVersion");
        assertThat(r.body().toString()).doesNotContain("Exception");

        assertThat(upload("not json at all").status()).isEqualTo(400);
        assertThat(upload("[1,2]").status()).isEqualTo(400);
        assertThat(upload("").status()).isEqualTo(400);
        assertThat(count()).isZero();
    }

    @Test
    void duplicateProjectKeysAre400() throws Exception {
        Map<String, Object> doc = CoverageTestDocuments.document(CoverageTestDocuments.project("A", 80, 80),
                CoverageTestDocuments.project("A", 81, 81));
        Reply r = upload(json.writeValueAsString(doc));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().toString()).contains("duplicate project key");
        assertThat(count()).isZero();
    }

    @Test
    void anOversizedBodyIs400() throws Exception {
        Map<String, Object> doc = CoverageTestDocuments.valid();
        doc.put("padding", "x".repeat(2 * 1024 * 1024 + 10));
        Reply r = upload(json.writeValueAsString(doc));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().toString()).contains("larger than");
        assertThat(count()).isZero();
    }

    @Test
    void listIsPaginatedNewestFirstWithoutDocumentsAndCappedAtFifty() throws Exception {
        for (int i = 0; i < 55; i++) {
            clock.advance(java.time.Duration.ofMinutes(1));
            service.upload(CoverageTestDocuments.valid(), "u" + i);
        }
        JsonNode first = get(RUNS + "?page=0&size=1000").object();
        assertThat(first.get("size").asInt()).isEqualTo(50);
        assertThat(first.get("content").size()).isEqualTo(50);
        assertThat(first.get("totalElements").asInt()).isEqualTo(55);
        assertThat(first.get("totalPages").asInt()).isEqualTo(2);
        assertThat(first.get("content").get(0).get("uploadedBy").asText()).isEqualTo("u54");
        assertThat(first.get("content").get(0).has("document")).isFalse();
        assertThat(first.get("content").get(0).get("summary").get("projectCount").asInt()).isEqualTo(2);

        JsonNode second = get(RUNS + "?page=1&size=50").object();
        assertThat(second.get("content").size()).isEqualTo(5);
        assertThat(second.get("content").get(4).get("uploadedBy").asText()).isEqualTo("u0");

        assertThat(get(RUNS).object().get("size").asInt()).isEqualTo(20);
        assertThat(get(RUNS + "?size=abc").status()).isEqualTo(400);
    }

    @Test
    void retentionKeepsOnlyTheNewestRunsInTheDatabase() {
        int keep = properties.retainedRuns();
        String first = null;
        String last = null;
        for (int i = 0; i < keep + 1; i++) {
            clock.advance(java.time.Duration.ofMinutes(1));
            last = service.upload(CoverageTestDocuments.valid(), "u").runId();
            if (i == 0) {
                first = last;
            }
        }
        assertThat(count()).isEqualTo(keep);
        assertThat(exists(first)).isFalse();
        assertThat(exists(last)).isTrue();
    }

    private long count() {
        return jdbc.queryForObject("select count(*) from config_coverage_run", Long.class);
    }

    private boolean exists(String runId) {
        return jdbc.queryForObject("select count(*) from config_coverage_run where run_id = ?", Long.class, runId) > 0;
    }
}
