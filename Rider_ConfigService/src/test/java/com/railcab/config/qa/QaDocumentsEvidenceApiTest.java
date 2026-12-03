package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.configtest.support.ConfigIntegrationTest;

/**
 * Whole-application HTTP tests (JPA adapters, H2 in PostgreSQL mode) of the API documents (category and module, delete) and of
 * the evidence (screenshots) of scenarios in runs and in the results of a test case.
 */
class QaDocumentsEvidenceApiTest extends ConfigIntegrationTest {

    private static final String QA = "/api/v1/config/qa";
    private static final String DOCS = QA + "/documents";
    private static final String RUNS = QA + "/runs";

    @BeforeEach
    void clean() {
        jdbc.update("delete from config_qa_document");
        jdbc.update("delete from config_qa_test_case");
        jdbc.update("delete from config_qa_run");
    }

    private Reply get(String path) {
        return call("GET", path, Map.of("Authorization", "Bearer " + userToken("viewer-1")), null);
    }

    private Reply send(String method, String path, String body) {
        return call(method, path, Map.of("Authorization", "Bearer " + userToken("author-1")), body);
    }

    private Reply saveDoc(String name, String title, String category, String module) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("title", title);
        body.put("markdown", "# " + title);
        if (category != null) {
            body.put("category", category);
        }
        if (module != null) {
            body.put("module", module);
        }
        return send("POST", DOCS, json.writeValueAsString(body));
    }

    // ---- documents ----

    @Test
    void anUploadWithoutACategoryStaysAQaDocument() throws Exception {
        Reply r = saveDoc("test-plan", "Test plan", null, null);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.object().get("category").asText()).isEqualTo("QA");
        assertThat(r.object().get("module").isNull()).isTrue();
        JsonNode read = get(DOCS + "/test-plan").object();
        assertThat(read.get("category").asText()).isEqualTo("QA");
        assertThat(read.get("markdown").asText()).isEqualTo("# Test plan");
    }

    @Test
    void anApiDocumentHasACategoryAndAModuleAndTheListCanBeFiltered() throws Exception {
        saveDoc("test-plan", "Test plan", null, null);
        assertThat(saveDoc("api-wallet", "Wallet API", "API", "wallet").status()).isEqualTo(200);
        assertThat(saveDoc("api-uam", "UAM API", "API", "uam").status()).isEqualTo(200);
        JsonNode all = get(DOCS).object();
        assertThat(all.size()).isEqualTo(3);
        JsonNode api = get(DOCS + "?category=API").object();
        assertThat(api.size()).isEqualTo(2);
        assertThat(api.get(0).get("category").asText()).isEqualTo("API");
        assertThat(api.get(0).get("module").asText()).isIn("wallet", "uam");
        assertThat(api.get(0).has("markdown")).isFalse();
        assertThat(api.get(0).get("sizeBytes").asInt()).isPositive();
        JsonNode qa = get(DOCS + "?category=QA").object();
        assertThat(qa.size()).isEqualTo(1);
        assertThat(qa.get(0).get("name").asText()).isEqualTo("test-plan");
        assertThat(get(DOCS + "?category=OTHER").status()).isEqualTo(400);
        assertThat(get(DOCS + "/api-wallet").object().get("module").asText()).isEqualTo("wallet");
    }

    @Test
    void aBadApiDocumentIs400() throws Exception {
        assertThat(saveDoc("api-wallet", "t", "API", null).status()).isEqualTo(400);
        Reply wrongName = saveDoc("wallet", "t", "API", "wallet");
        assertThat(wrongName.status()).isEqualTo(400);
        assertThat(wrongName.body().toString()).contains("api-<module>");
        assertThat(saveDoc("api-x", "t", "DOCS", "x").status()).isEqualTo(400);
        assertThat(saveDoc("api-Wallet", "t", "API", "Wallet").status()).isEqualTo(400);
        assertThat(get(DOCS).object().size()).isZero();
    }

    @Test
    void aDocumentCanBeReplacedAndDeleted() throws Exception {
        saveDoc("api-wallet", "v1", "API", "wallet");
        saveDoc("api-wallet", "v2", "API", "wallet");
        assertThat(get(DOCS).object().size()).isEqualTo(1);
        assertThat(get(DOCS + "/api-wallet").object().get("title").asText()).isEqualTo("v2");
        Reply deleted = send("DELETE", DOCS + "/api-wallet", null);
        assertThat(deleted.status()).isEqualTo(200);
        assertThat(get(DOCS + "/api-wallet").status()).isEqualTo(404);
        Reply again = send("DELETE", DOCS + "/api-wallet", null);
        assertThat(again.status()).isEqualTo(404);
        assertThat(again.body().get("message").asText()).isEqualTo("QA document not found");
        assertThat(call("DELETE", DOCS + "/api-wallet", Map.of(), null).status()).isEqualTo(401);
    }

    // ---- evidence ----

    private Reply upload(int build, String when, List<Map<String, Object>> scenarios) throws Exception {
        Map<String, Object> run = new LinkedHashMap<>();
        run.put("environment", "qa");
        run.put("tags", "@regression");
        run.put("jenkinsJob", "qa-job");
        run.put("jenkinsBuildNumber", build);
        run.put("startedAt", when);
        run.put("durationMs", 1000);
        run.put("workspace", "UI");
        run.put("release", "QA_REG_OCT26_R1");
        run.put("scenarios", scenarios);
        return send("POST", RUNS, json.writeValueAsString(run));
    }

    private static Map<String, Object> scenario(String name, String status, List<Map<String, Object>> evidence) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("feature", "screens.feature");
        s.put("name", name);
        s.put("tags", List.of("@wallet", "@regression", "@screen-wallet.home"));
        s.put("status", status);
        s.put("durationMs", 50);
        if ("FAILED".equals(status)) {
            s.put("failureMessage", "boom");
        }
        if (evidence != null) {
            s.put("evidence", evidence);
        }
        return s;
    }

    private static Map<String, Object> evidence(String documentId, String kind, String name) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("documentId", documentId);
        e.put("kind", kind);
        if (name != null) {
            e.put("name", name);
        }
        return e;
    }

    @Test
    void evidenceIsStoredAndComesBackInTheRunDetail() throws Exception {
        Reply r = upload(1, "2026-10-26T08:00:00Z", List.of(
                scenario("Wallet opens", "PASSED", List.of(evidence("doc-1", "SCREEN", "Screenshot"))),
                scenario("Wallet fails", "FAILED", List.of(evidence("doc-2", "FAILURE", "Failure screenshot"))),
                scenario("No screenshot", "PASSED", null)));
        assertThat(r.status()).isEqualTo(201);
        JsonNode detail = get(RUNS + "/" + r.object().get("id").asText()).object().get("scenarios");
        assertThat(detail.get(0).get("evidence").get(0).get("documentId").asText()).isEqualTo("doc-1");
        assertThat(detail.get(0).get("evidence").get(0).get("kind").asText()).isEqualTo("SCREEN");
        assertThat(detail.get(0).get("evidence").get(0).get("name").asText()).isEqualTo("Screenshot");
        assertThat(detail.get(1).get("evidence").get(0).get("kind").asText()).isEqualTo("FAILURE");
        assertThat(detail.get(2).get("evidence").isArray()).isTrue();
        assertThat(detail.get(2).get("evidence").size()).isZero();
    }

    @Test
    void evidenceComesBackInTheResultsOfATestCase() throws Exception {
        upload(1, "2026-10-26T08:00:00Z", List.of(scenario("Wallet opens", "FAILED", List.of(evidence("doc-fail", "FAILURE", null)))));
        upload(2, "2026-10-27T08:00:00Z", List.of(scenario("Wallet opens", "PASSED", List.of(evidence("doc-ok", "SCREEN", "Screenshot")))));
        String id = get(QA + "/test-cases?workspace=UI").object().get("items").get(0).get("id").asText();
        JsonNode history = get(QA + "/test-cases/" + id).object().get("history");
        assertThat(history.size()).isEqualTo(2);
        assertThat(history.get(0).get("evidence").get(0).get("documentId").asText()).isEqualTo("doc-ok");
        assertThat(history.get(0).get("evidence").get(0).get("kind").asText()).isEqualTo("SCREEN");
        assertThat(history.get(1).get("evidence").get(0).get("documentId").asText()).isEqualTo("doc-fail");
        assertThat(history.get(1).get("evidence").get(0).get("name").isNull()).isTrue();
    }

    @Test
    void anOldUploadWithoutEvidenceStillWorks() throws Exception {
        Reply r = upload(1, "2026-10-26T08:00:00Z", List.of(scenario("Wallet opens", "PASSED", null)));
        assertThat(r.status()).isEqualTo(201);
        String id = get(QA + "/test-cases?workspace=UI").object().get("items").get(0).get("id").asText();
        assertThat(get(QA + "/test-cases/" + id).object().get("history").get(0).get("evidence").size()).isZero();
    }

    @Test
    void badEvidenceIs400() throws Exception {
        assertThat(upload(1, "2026-10-26T08:00:00Z", List.of(scenario("a", "PASSED", List.of(evidence("has space", "SCREEN", null))))).status())
                .isEqualTo(400);
        assertThat(upload(2, "2026-10-26T08:00:00Z", List.of(scenario("a", "PASSED", List.of(evidence("doc-1", "VIDEO", null))))).status())
                .isEqualTo(400);
        assertThat(upload(3, "2026-10-26T08:00:00Z", List.of(scenario("a", "PASSED", List.of(evidence("doc-1", "SCREEN", "n".repeat(101)))))).status())
                .isEqualTo(400);
        List<Map<String, Object>> four = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            four.add(evidence("doc-" + i, "SCREEN", null));
        }
        Reply tooMany = upload(4, "2026-10-26T08:00:00Z", List.of(scenario("a", "PASSED", four)));
        assertThat(tooMany.status()).isEqualTo(400);
        assertThat(tooMany.body().toString()).contains("scenarios[0].evidence");
        assertThat(jdbc.queryForObject("select count(*) from config_qa_run", Long.class)).isZero();
    }
}
