package com.railcab.config.qa;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.configtest.support.ConfigIntegrationTest;

/**
 * Whole-application HTTP tests of the API endpoint inventory on the JPA adapter (H2 in PostgreSQL mode, real JWTs): the
 * catalog sync, calls recorded from uploaded runs, the table with its coverage, one endpoint, the CSV and the filters.
 */
class QaEndpointApiTest extends ConfigIntegrationTest {

    private static final String QA = "/api/v1/config/qa";
    private static final String ENDPOINTS = QA + "/endpoints";

    @BeforeEach
    void clean() {
        jdbc.update("delete from config_qa_endpoint");
        jdbc.update("delete from config_qa_test_case");
        jdbc.update("delete from config_qa_run");
    }

    private Reply get(String path) {
        return call("GET", path, Map.of("Authorization", "Bearer " + userToken("viewer-1")), null);
    }

    private Reply post(String path, String body) {
        return call("POST", path, Map.of("Authorization", "Bearer " + userToken("publisher-1")), body);
    }

    private static Map<String, Object> catalogEntry(int id, String name, String path, String operation, String module, String sub) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("privilegeId", id);
        m.put("privilegeName", name);
        m.put("path", path);
        m.put("service", "rider-uam");
        m.put("module", module);
        m.put("subModule", sub);
        m.put("operation", operation);
        m.put("description", "Allows " + name);
        return m;
    }

    private Reply sync(List<Map<String, Object>> entries) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", "privilege.json");
        body.put("entries", entries);
        return post(ENDPOINTS + "/sync", json.writeValueAsString(body));
    }

    private List<Map<String, Object>> catalog() {
        return List.of(catalogEntry(1, "USER_LIST", "/api/v1/uam/users", "LIST", "ACCESS", "USERS"),
                catalogEntry(2, "USER_READ", "/api/v1/uam/users/{userId}", "READ", "ACCESS", "USERS"),
                catalogEntry(3, "ROLE_LIST", "/api/v1/uam/roles", "LIST", "ACCESS", "ROLES"),
                catalogEntry(4, "CITY_LIST", "/api/v1/config/cities", "LIST", "CONFIGURATION", "MASTER"));
    }

    private static Map<String, Object> call(String method, String path, int count, int... statuses) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("method", method);
        m.put("path", path);
        m.put("count", count);
        List<Integer> list = new ArrayList<>();
        for (int s : statuses) {
            list.add(s);
        }
        m.put("status", list);
        return m;
    }

    private Reply upload(int build, String when, String name, List<Map<String, Object>> endpoints) throws Exception {
        Map<String, Object> scenario = new LinkedHashMap<>();
        scenario.put("feature", "users.feature");
        scenario.put("name", name);
        scenario.put("tags", List.of("@uam", "@regression"));
        scenario.put("status", "PASSED");
        scenario.put("durationMs", 20);
        scenario.put("endpoints", endpoints);
        Map<String, Object> run = new LinkedHashMap<>();
        run.put("environment", "qa");
        run.put("tags", "@regression");
        run.put("jenkinsJob", "qa-job");
        run.put("jenkinsBuildNumber", build);
        run.put("startedAt", when);
        run.put("durationMs", 1000);
        run.put("workspace", "API");
        run.put("release", "QA_REG_OCT26_R1");
        run.put("scenarios", List.of(scenario));
        return post(QA + "/runs", json.writeValueAsString(run));
    }

    private void seed() throws Exception {
        assertThat(sync(catalog()).status()).isEqualTo(200);
        assertThat(upload(1, "2026-10-26T08:00:00Z", "Lists users",
                List.of(call("GET", "/api/v1/uam/users", 2, 200), call("GET", "/api/v1/uam/users/42", 1, 200, 404),
                        call("POST", "/api/v1/uam/ghost/9", 1, 500))).status()).isEqualTo(201);
    }

    // ---- security ----

    @Test
    void everyEndpointNeedsAToken() {
        assertThat(anonymous("GET", ENDPOINTS).status()).isEqualTo(401);
        assertThat(anonymous("GET", ENDPOINTS + "/x").status()).isEqualTo(401);
        assertThat(anonymous("GET", ENDPOINTS + "/export").status()).isEqualTo(401);
        assertThat(anonymous("GET", ENDPOINTS + "/filters").status()).isEqualTo(401);
        assertThat(call("POST", ENDPOINTS + "/sync", Map.of(), "{}").status()).isEqualTo(401);
    }

    // ---- sync ----

    @Test
    void syncStoresTheCatalogAndAnswersWithTheCounts() throws Exception {
        Reply r = sync(catalog());
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.object().get("received").asInt()).isEqualTo(4);
        assertThat(r.object().get("created").asInt()).isEqualTo(4);
        assertThat(r.object().get("retired").asInt()).isZero();
        assertThat(jdbc.queryForObject("select count(*) from config_qa_endpoint", Long.class)).isEqualTo(4);
        Reply again = sync(catalog());
        assertThat(again.object().get("created").asInt()).isZero();
        assertThat(again.object().get("updated").asInt()).isEqualTo(4);
        assertThat(jdbc.queryForObject("select count(*) from config_qa_endpoint", Long.class)).isEqualTo(4);
    }

    @Test
    void aBadCatalogIs400WithFieldErrors() throws Exception {
        Reply r = sync(List.of(catalogEntry(1, "X", "no-slash", "READ", "M", "S")));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().get("errorCode").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(r.body().toString()).contains("entries[0].path");
        assertThat(post(ENDPOINTS + "/sync", "not json").status()).isEqualTo(400);
        assertThat(post(ENDPOINTS + "/sync", "{}").status()).isEqualTo(400);
        assertThat(post(ENDPOINTS + "/sync", "[]").status()).isEqualTo(400);
        assertThat(jdbc.queryForObject("select count(*) from config_qa_endpoint", Long.class)).isZero();
    }

    // ---- calls from runs ----

    @Test
    void anUploadWithCallsFeedsTheInventoryAndAReplacedUploadDoesNot() throws Exception {
        seed();
        JsonNode first = get(ENDPOINTS).object();
        assertThat(first.get("coverage").get("documented").asInt()).isEqualTo(4);
        assertThat(first.get("coverage").get("tested").asInt()).isEqualTo(2);
        assertThat(first.get("coverage").get("untested").asInt()).isEqualTo(2);
        assertThat(first.get("coverage").get("coveragePct").asDouble()).isEqualTo(50.0);
        assertThat(first.get("coverage").get("undocumentedTested").asInt()).isEqualTo(1);
        assertThat(first.get("coverage").get("totalEndpoints").asInt()).isEqualTo(5);
        assertThat(first.get("coverage").get("mappedScenarios").asInt()).isEqualTo(1);
        assertThat(first.get("coverage").get("lastSyncedAt").asText()).startsWith("2026-");
        assertThat(upload(1, "2026-10-26T08:00:00Z", "Lists users", List.of(call("GET", "/api/v1/uam/users", 2, 200))).status())
                .isEqualTo(201);
        JsonNode users = get(ENDPOINTS + "?q=USER_LIST").object().get("items").get(0);
        assertThat(users.get("hitCount").asInt()).isEqualTo(1);
        assertThat(users.get("callCount").asInt()).isEqualTo(2);
        assertThat(upload(2, "2026-10-27T08:00:00Z", "Lists users again", List.of(call("GET", "/api/v1/uam/users", 3, 200))).status())
                .isEqualTo(201);
        JsonNode after = get(ENDPOINTS + "?q=USER_LIST").object().get("items").get(0);
        assertThat(after.get("hitCount").asInt()).isEqualTo(2);
        assertThat(after.get("callCount").asInt()).isEqualTo(5);
        assertThat(after.get("mappedCount").asInt()).isEqualTo(2);
        assertThat(after.get("lastHitAt").asText()).startsWith("2026-10-27");
    }

    @Test
    void tooManyOrBadEndpointEntriesInAScenarioAre400() throws Exception {
        List<Map<String, Object>> many = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            many.add(call("GET", "/a/" + i, 1));
        }
        Reply tooMany = upload(1, "2026-10-26T08:00:00Z", "x", many);
        assertThat(tooMany.status()).isEqualTo(400);
        assertThat(tooMany.body().toString()).contains("scenarios[0].endpoints");
        assertThat(upload(2, "2026-10-26T08:00:00Z", "x", List.of(call("FETCH", "/a", 1))).status()).isEqualTo(400);
        assertThat(upload(3, "2026-10-26T08:00:00Z", "x", List.of(call("GET", "no-slash", 1))).status()).isEqualTo(400);
        assertThat(upload(4, "2026-10-26T08:00:00Z", "x", List.of(call("GET", "/a", 0))).status()).isEqualTo(400);
        assertThat(upload(5, "2026-10-26T08:00:00Z", "x", List.of(call("GET", "/a", 1, 42))).status()).isEqualTo(400);
        assertThat(jdbc.queryForObject("select count(*) from config_qa_run", Long.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from config_qa_endpoint", Long.class)).isZero();
    }

    // ---- reading ----

    @Test
    void theTableFiltersAndPages() throws Exception {
        seed();
        JsonNode all = get(ENDPOINTS).object();
        assertThat(all.get("totalElements").asInt()).isEqualTo(5);
        assertThat(all.get("items").get(0).get("module").asText()).isEqualTo("ACCESS");
        assertThat(get(ENDPOINTS + "?tested=true").object().get("totalElements").asInt()).isEqualTo(3);
        assertThat(get(ENDPOINTS + "?tested=false&documented=true").object().get("totalElements").asInt()).isEqualTo(2);
        assertThat(get(ENDPOINTS + "?documented=false").object().get("items").get(0).get("path").asText()).isEqualTo("/api/v1/uam/ghost/{id}");
        assertThat(get(ENDPOINTS + "?module=ACCESS&subModule=ROLES").object().get("totalElements").asInt()).isEqualTo(1);
        assertThat(get(ENDPOINTS + "?method=get").object().get("totalElements").asInt()).isEqualTo(4);
        assertThat(get(ENDPOINTS + "?q=cities").object().get("totalElements").asInt()).isEqualTo(1);
        assertThat(get(ENDPOINTS + "?q=50%25").object().get("totalElements").asInt()).isZero();
        assertThat(get(ENDPOINTS + "?page=1&size=2").object().get("items").size()).isEqualTo(2);
        assertThat(get(ENDPOINTS + "?size=9999").object().get("size").asInt()).isEqualTo(50);
        assertThat(get(ENDPOINTS + "?method=FETCH").status()).isEqualTo(400);
        assertThat(get(ENDPOINTS + "?tested=maybe").status()).isEqualTo(400);
        assertThat(get(ENDPOINTS + "?documented=perhaps").status()).isEqualTo(400);
    }

    @Test
    void oneEndpointListsTheTestsThatCalledIt() throws Exception {
        seed();
        String id = get(ENDPOINTS + "?q=USER_READ").object().get("items").get(0).get("id").asText();
        JsonNode detail = get(ENDPOINTS + "/" + id).object();
        assertThat(detail.get("path").asText()).isEqualTo("/api/v1/uam/users/{userId}");
        assertThat(detail.get("operation").asText()).isEqualTo("READ");
        assertThat(detail.get("description").asText()).isEqualTo("Allows USER_READ");
        assertThat(detail.get("hitCount").asInt()).isEqualTo(1);
        assertThat(detail.get("tests").size()).isEqualTo(1);
        assertThat(detail.get("tests").get(0).get("name").asText()).isEqualTo("Lists users");
        assertThat(detail.get("tests").get(0).get("status").asText()).isEqualTo("PASSED");
        assertThat(detail.get("tests").get(0).get("testKey").asText()).isEqualTo("uam:users:lists-users");
        Reply missing = get(ENDPOINTS + "/nope");
        assertThat(missing.status()).isEqualTo(404);
        assertThat(missing.body().get("message").asText()).isEqualTo("QA endpoint not found");
    }

    @Test
    void exportIsCsv() throws Exception {
        seed();
        HttpResponse<String> r = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + ENDPOINTS + "/export?tested=true"))
                .header("Authorization", "Bearer " + userToken("viewer-1")).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.headers().firstValue("Content-Type").orElse("")).startsWith("text/csv");
        assertThat(r.headers().firstValue("Content-Disposition").orElse("")).contains("qa-endpoints.csv");
        String[] lines = r.body().split("\r\n");
        assertThat(lines).hasSize(4);
        assertThat(lines[0]).startsWith("method,path,privilegeName,module,subModule,documented,hitCount");
        assertThat(r.body()).contains("\"/api/v1/uam/users\"", "\"USER_LIST\"", "\"uam:users:lists-users\"");
    }

    @Test
    void filtersListModulesAndMethods() throws Exception {
        seed();
        JsonNode f = get(ENDPOINTS + "/filters").object();
        assertThat(f.get("modules").size()).isEqualTo(3);
        assertThat(f.get("modules").get(0).get("module").asText()).isEqualTo("ACCESS");
        assertThat(f.get("modules").get(0).get("subModules").size()).isEqualTo(2);
        assertThat(f.get("methods").get(0).asText()).isEqualTo("GET");
        assertThat(f.get("methods").get(1).asText()).isEqualTo("POST");
    }

    @Test
    void anEmptyInventoryAnswersWithZeros() {
        JsonNode page = get(ENDPOINTS).object();
        assertThat(page.get("items").size()).isZero();
        assertThat(page.get("coverage").get("documented").asInt()).isZero();
        assertThat(page.get("coverage").get("coveragePct").asDouble()).isZero();
        assertThat(page.get("coverage").get("lastSyncedAt").isNull()).isTrue();
        assertThat(get(ENDPOINTS + "/filters").object().get("modules").size()).isZero();
    }
}
