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
 * Whole-application HTTP tests of the Test Case Studio API on the JPA adapter (H2 in PostgreSQL mode, real JWTs): the
 * envelope, the field names of the contract, validation, versions, numbers that are never reused, and the export.
 */
class QaStudioApiTest extends ConfigIntegrationTest {

    private static final String CASES = "/api/v1/config/qa/studio/cases";

    @BeforeEach
    void clean() {
        jdbc.update("delete from config_qa_studio_case");
        jdbc.update("delete from config_qa_studio_counter");
    }

    private Reply get(String path) {
        return call("GET", path, Map.of("Authorization", "Bearer " + userToken("viewer-1")), null);
    }

    private Reply send(String method, String path, String body) {
        return call(method, path, Map.of("Authorization", "Bearer " + userToken("author-1")), body);
    }

    private static Map<String, Object> assertion(String type, String path, String name, Object expected) {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("type", type);
        a.put("path", path);
        a.put("name", name);
        a.put("expected", expected);
        return a;
    }

    private static Map<String, Object> caseBody(String name, String module, String method, String path, Boolean enabled, Long version) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", name);
        m.put("description", "Checks " + name);
        m.put("module", module);
        m.put("subModule", "users");
        m.put("suite", "REGRESSION");
        if (enabled != null) {
            m.put("enabled", enabled);
        }
        m.put("auth", "QA_ADMIN");
        m.put("method", method);
        m.put("path", path);
        m.put("query", Map.of("page", "0"));
        m.put("headers", Map.of("Accept", "application/json"));
        m.put("body", "POST".equals(method) ? "{\"name\":\"x\"}" : null);
        m.put("assertions", List.of(assertion("STATUS", null, null, List.of(200, 201)), assertion("JSON_PATH_EXISTS", "$.responseObject.id", null, null),
                assertion("MAX_TIME_MS", null, null, 3000)));
        if (version != null) {
            m.put("version", version);
        }
        return m;
    }

    private Reply create(Map<String, Object> body) throws Exception {
        return send("POST", CASES, json.writeValueAsString(body));
    }

    private String createId(String name) throws Exception {
        return create(caseBody(name, "uam", "GET", "/api/v1/uam/users", null, null)).object().get("id").asText();
    }

    // ---- security ----

    @Test
    void everyEndpointNeedsAToken() {
        assertThat(anonymous("GET", CASES).status()).isEqualTo(401);
        assertThat(anonymous("GET", CASES + "/x").status()).isEqualTo(401);
        assertThat(anonymous("GET", CASES + "/export").status()).isEqualTo(401);
        assertThat(call("POST", CASES, Map.of(), "{}").status()).isEqualTo(401);
        assertThat(call("PUT", CASES + "/x", Map.of(), "{}").status()).isEqualTo(401);
        assertThat(call("PATCH", CASES + "/x/enabled", Map.of(), "{}").status()).isEqualTo(401);
        assertThat(call("DELETE", CASES + "/x", Map.of(), null).status()).isEqualTo(401);
    }

    // ---- create and read ----

    @Test
    void createReturns201WithTheContractFieldsAndTheServerNumber() throws Exception {
        Reply r = create(caseBody("Lists users", "uam", "GET", "/api/v1/uam/users", null, null));
        assertThat(r.status()).isEqualTo(201);
        JsonNode c = r.object();
        assertThat(c.get("id").asText()).hasSize(36);
        assertThat(c.get("tcId").asText()).isEqualTo("ROU_ST_001");
        assertThat(c.get("name").asText()).isEqualTo("Lists users");
        assertThat(c.get("description").asText()).isEqualTo("Checks Lists users");
        assertThat(c.get("module").asText()).isEqualTo("uam");
        assertThat(c.get("subModule").asText()).isEqualTo("users");
        assertThat(c.get("suite").asText()).isEqualTo("REGRESSION");
        assertThat(c.get("enabled").asBoolean()).isFalse();
        assertThat(c.get("auth").asText()).isEqualTo("QA_ADMIN");
        assertThat(c.get("method").asText()).isEqualTo("GET");
        assertThat(c.get("path").asText()).isEqualTo("/api/v1/uam/users");
        assertThat(c.get("query").get("page").asText()).isEqualTo("0");
        assertThat(c.get("headers").get("Accept").asText()).isEqualTo("application/json");
        assertThat(c.get("body").isNull()).isTrue();
        assertThat(c.get("assertions").size()).isEqualTo(3);
        assertThat(c.get("assertions").get(0).get("type").asText()).isEqualTo("STATUS");
        assertThat(c.get("assertions").get(0).get("expected").get(1).asInt()).isEqualTo(201);
        assertThat(c.get("assertions").get(1).get("path").asText()).isEqualTo("$.responseObject.id");
        assertThat(c.get("assertions").get(2).get("expected").asInt()).isEqualTo(3000);
        assertThat(c.get("version").asLong()).isZero();
        assertThat(c.get("createdBy").asText()).isEqualTo("author-1");
        assertThat(c.get("updatedBy").asText()).isEqualTo("author-1");
        assertThat(c.get("createdAt").asText()).startsWith("20");
        assertThat(c.get("updatedAt").asText()).startsWith("20");
        assertThat(create(caseBody("Second", "uam", "GET", "/api/v1/uam/roles", null, null)).object().get("tcId").asText()).isEqualTo("ROU_ST_002");
    }

    @Test
    void aBodyAndAnEnabledFlagArePassedOn() throws Exception {
        JsonNode c = create(caseBody("Creates user", "uam", "POST", "/api/v1/uam/users", true, null)).object();
        assertThat(c.get("enabled").asBoolean()).isTrue();
        assertThat(c.get("body").asText()).isEqualTo("{\"name\":\"x\"}");
        assertThat(get(CASES + "/" + c.get("id").asText()).object().get("body").asText()).isEqualTo("{\"name\":\"x\"}");
    }

    @Test
    void getReturnsTheWholeCaseAndAnUnknownIdIs404() throws Exception {
        String id = createId("Lists users");
        JsonNode c = get(CASES + "/" + id).object();
        assertThat(c.get("assertions").size()).isEqualTo(3);
        assertThat(c.get("tcId").asText()).isEqualTo("ROU_ST_001");
        Reply missing = get(CASES + "/nope");
        assertThat(missing.status()).isEqualTo(404);
        assertThat(missing.body().get("message").asText()).isEqualTo("QA studio case not found");
        assertThat(missing.body().toString()).doesNotContain("Exception");
    }

    @Test
    void theListHasNoBodyOrAssertionsButTheirCountAndPagesAndFilters() throws Exception {
        createId("Lists users");
        create(caseBody("Pay money", "wallet", "POST", "/api/v1/wallet/pay", true, null));
        create(caseBody("Read wallet", "wallet", "GET", "/api/v1/wallet/me", false, null));
        JsonNode all = get(CASES).object();
        assertThat(all.get("totalElements").asInt()).isEqualTo(3);
        assertThat(all.get("items").get(0).get("tcId").asText()).isEqualTo("ROU_ST_001");
        assertThat(all.get("items").get(0).has("body")).isFalse();
        assertThat(all.get("items").get(0).has("assertions")).isFalse();
        assertThat(all.get("items").get(0).get("assertionCount").asInt()).isEqualTo(3);
        assertThat(get(CASES + "?module=wallet").object().get("totalElements").asInt()).isEqualTo(2);
        assertThat(get(CASES + "?subModule=users").object().get("totalElements").asInt()).isEqualTo(3);
        assertThat(get(CASES + "?suite=REGRESSION&enabled=true").object().get("items").get(0).get("name").asText()).isEqualTo("Pay money");
        assertThat(get(CASES + "?enabled=false").object().get("totalElements").asInt()).isEqualTo(2);
        assertThat(get(CASES + "?q=MONEY").object().get("totalElements").asInt()).isEqualTo(1);
        assertThat(get(CASES + "?q=ROU_ST_003").object().get("items").get(0).get("name").asText()).isEqualTo("Read wallet");
        assertThat(get(CASES + "?q=wallet/me").object().get("totalElements").asInt()).isEqualTo(1);
        assertThat(get(CASES + "?q=50%25").object().get("totalElements").asInt()).isZero();
        assertThat(get(CASES + "?page=1&size=2").object().get("items").size()).isEqualTo(1);
        assertThat(get(CASES + "?size=9999").object().get("size").asInt()).isEqualTo(50);
        assertThat(get(CASES + "?suite=FAST").status()).isEqualTo(400);
        assertThat(get(CASES + "?enabled=maybe").status()).isEqualTo(400);
    }

    // ---- validation ----

    @Test
    void aBadCaseIs400WithTheFieldNames() throws Exception {
        Map<String, Object> bad = caseBody("ab", "UAM", "GET", "http://evil.example/api/x", null, null);
        bad.put("headers", Map.of("Authorization", "Bearer abcdefghijklmnop"));
        bad.put("assertions", List.of(assertion("MAX_TIME_MS", null, null, 100)));
        Reply r = create(bad);
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().get("errorCode").asText()).isEqualTo("VALIDATION_ERROR");
        String errors = r.body().get("responseObject").toString();
        assertThat(errors).contains("name", "module", "path", "headers[Authorization]", "assertions");
        assertThat(errors).doesNotContain("abcdefghijklmnop");
        assertThat(jdbc.queryForObject("select count(*) from config_qa_studio_case", Long.class)).isZero();
    }

    @Test
    void secretsAndTricksAreRefused() throws Exception {
        Map<String, Object> withSecretBody = caseBody("Creates user", "uam", "POST", "/api/v1/uam/users", null, null);
        withSecretBody.put("body", "{\"password\":\"hunter2\"}");
        assertThat(create(withSecretBody).status()).isEqualTo(400);
        Map<String, Object> traversal = caseBody("Traversal", "uam", "GET", "/api/../admin", null, null);
        assertThat(create(traversal).status()).isEqualTo(400);
        Map<String, Object> withQuery = caseBody("Query in path", "uam", "GET", "/api/v1/uam/users?x=1", null, null);
        assertThat(create(withQuery).status()).isEqualTo(400);
        Map<String, Object> getWithBody = caseBody("Get with body", "uam", "GET", "/api/v1/uam/users", null, null);
        getWithBody.put("body", "{}");
        assertThat(create(getWithBody).status()).isEqualTo(400);
        Map<String, Object> badJson = caseBody("Bad json", "uam", "POST", "/api/v1/uam/users", null, null);
        badJson.put("body", "{nope");
        assertThat(create(badJson).status()).isEqualTo(400);
        Map<String, Object> tooMany = caseBody("Too many", "uam", "GET", "/api/v1/uam/users", null, null);
        List<Object> twentyOne = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            twentyOne.add(assertion("STATUS", null, null, List.of(200)));
        }
        tooMany.put("assertions", twentyOne);
        assertThat(create(tooMany).status()).isEqualTo(400);
        assertThat(send("POST", CASES, "not json").status()).isEqualTo(400);
        assertThat(send("POST", CASES, "[]").status()).isEqualTo(400);
        assertThat(send("POST", CASES, "{\"padding\":\"" + "x".repeat(130 * 1024) + "\"}").status()).isEqualTo(400);
        assertThat(jdbc.queryForObject("select count(*) from config_qa_studio_case", Long.class)).isZero();
    }

    // ---- update ----

    @Test
    void updateReplacesTheCaseAndRaisesTheVersion() throws Exception {
        String id = createId("Lists users");
        Reply r = send("PUT", CASES + "/" + id, json.writeValueAsString(caseBody("Pay money", "wallet", "POST", "/api/v1/wallet/pay", true, 0L)));
        assertThat(r.status()).isEqualTo(200);
        JsonNode c = r.object();
        assertThat(c.get("tcId").asText()).isEqualTo("ROU_ST_001");
        assertThat(c.get("name").asText()).isEqualTo("Pay money");
        assertThat(c.get("version").asLong()).isEqualTo(1);
        assertThat(c.get("enabled").asBoolean()).isTrue();
        assertThat(c.get("createdBy").asText()).isEqualTo("author-1");
    }

    @Test
    void aStaleVersionIs409AndAMissingVersionIs400() throws Exception {
        String id = createId("Lists users");
        assertThat(send("PUT", CASES + "/" + id, json.writeValueAsString(caseBody("One", "uam", "GET", "/api/x", null, 0L))).status()).isEqualTo(200);
        Reply stale = send("PUT", CASES + "/" + id, json.writeValueAsString(caseBody("Two", "uam", "GET", "/api/x", null, 0L)));
        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.body().get("message").asText()).contains("changed by someone else");
        assertThat(send("PUT", CASES + "/" + id, json.writeValueAsString(caseBody("Three", "uam", "GET", "/api/x", null, null))).status()).isEqualTo(400);
        assertThat(send("PUT", CASES + "/nope", json.writeValueAsString(caseBody("Four", "uam", "GET", "/api/x", null, 0L))).status()).isEqualTo(404);
        assertThat(get(CASES + "/" + id).object().get("name").asText()).isEqualTo("One");
    }

    // ---- switch, delete, numbers ----

    @Test
    void aCaseCanBeSwitchedAndTheFlagIsRequired() throws Exception {
        String id = createId("Lists users");
        Reply on = send("PATCH", CASES + "/" + id + "/enabled", "{\"enabled\":true}");
        assertThat(on.status()).isEqualTo(200);
        assertThat(on.object().get("enabled").asBoolean()).isTrue();
        assertThat(on.object().get("version").asLong()).isEqualTo(1);
        assertThat(send("PATCH", CASES + "/" + id + "/enabled", "{\"enabled\":false}").object().get("enabled").asBoolean()).isFalse();
        assertThat(send("PATCH", CASES + "/" + id + "/enabled", "{}").status()).isEqualTo(400);
        assertThat(send("PATCH", CASES + "/" + id + "/enabled", "nope").status()).isEqualTo(400);
        assertThat(send("PATCH", CASES + "/nope/enabled", "{\"enabled\":true}").status()).isEqualTo(404);
    }

    @Test
    void deleteRemovesTheCaseAndItsNumberIsNeverUsedAgain() throws Exception {
        String first = createId("One");
        String second = createId("Two");
        assertThat(send("DELETE", CASES + "/" + second, null).status()).isEqualTo(200);
        assertThat(send("DELETE", CASES + "/" + second, null).status()).isEqualTo(404);
        assertThat(get(CASES + "/" + second).status()).isEqualTo(404);
        assertThat(get(CASES).object().get("totalElements").asInt()).isEqualTo(1);
        assertThat(create(caseBody("Three", "uam", "GET", "/api/x", null, null)).object().get("tcId").asText()).isEqualTo("ROU_ST_003");
        assertThat(send("DELETE", CASES + "/" + first, null).status()).isEqualTo(200);
        assertThat(create(caseBody("Four", "uam", "GET", "/api/x", null, null)).object().get("tcId").asText()).isEqualTo("ROU_ST_004");
    }

    // ---- export ----

    @Test
    void exportReturnsTheEnabledCasesWithTheirBodyAndAssertions() throws Exception {
        createId("Off one");
        create(caseBody("Creates user", "uam", "POST", "/api/v1/uam/users", true, null));
        create(caseBody("Pay money", "wallet", "POST", "/api/v1/wallet/pay", true, null));
        JsonNode exported = get(CASES + "/export").object();
        assertThat(exported.size()).isEqualTo(2);
        assertThat(exported.get(0).get("tcId").asText()).isEqualTo("ROU_ST_002");
        assertThat(exported.get(0).get("body").asText()).isEqualTo("{\"name\":\"x\"}");
        assertThat(exported.get(0).get("assertions").size()).isEqualTo(3);
        assertThat(exported.get(0).get("auth").asText()).isEqualTo("QA_ADMIN");
        assertThat(exported.get(1).get("tcId").asText()).isEqualTo("ROU_ST_003");
    }

    @Test
    void exportOfNothingIsAnEmptyList() {
        Reply r = get(CASES + "/export");
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.object().size()).isZero();
    }
}
