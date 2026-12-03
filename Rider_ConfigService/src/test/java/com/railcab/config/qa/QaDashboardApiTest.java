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
 * Whole-application HTTP tests of the QA dashboard API on the JPA adapters (H2 in PostgreSQL mode, real JWTs): the
 * envelope, validation, 404/409/503, the aggregates built by uploads, the filters, the CSV export and the test sets.
 */
class QaDashboardApiTest extends ConfigIntegrationTest {

    private static final String QA = "/api/v1/config/qa";
    private static final String RUNS = QA + "/runs";
    private static final String SETS = QA + "/test-sets";

    @BeforeEach
    void clean() {
        jdbc.update("delete from config_qa_test_case");
        jdbc.update("delete from config_qa_test_set");
        jdbc.update("delete from config_qa_run");
    }

    private Reply get(String path) {
        return call("GET", path, Map.of("Authorization", "Bearer " + userToken("viewer-1")), null);
    }

    private Reply send(String method, String path, String body) {
        return call(method, path, Map.of("Authorization", "Bearer " + userToken("qa-admin-1")), body);
    }

    private Reply post(String path, String body) {
        return send("POST", path, body);
    }

    private static Map<String, Object> scenario(String name, String status, String module, String message, String... extraTags) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("feature", module + ".feature");
        m.put("name", name);
        List<String> tags = new ArrayList<>(List.of("@" + module, "@regression"));
        tags.addAll(List.of(extraTags));
        for (String tag : extraTags) {
            if (tag.startsWith("@ROU_")) {
                m.put("tcId", tag.substring(1));
            }
        }
        m.put("tags", tags);
        m.put("status", status);
        m.put("durationMs", 250);
        m.put("failureMessage", message);
        return m;
    }

    private Reply upload(String workspace, String release, int build, String when, Map<String, Object>... scenarios) throws Exception {
        Map<String, Object> run = new LinkedHashMap<>();
        run.put("environment", "qa");
        run.put("tags", "@regression");
        run.put("jenkinsJob", "qa-job");
        run.put("jenkinsBuildNumber", build);
        run.put("startedAt", when);
        run.put("durationMs", 9000);
        run.put("workspace", workspace);
        if (release != null) {
            run.put("release", release);
        }
        run.put("scenarios", List.of(scenarios));
        return post(RUNS, json.writeValueAsString(run));
    }

    @SafeVarargs
    private void seedHistory(Map<String, Object>... extra) throws Exception {
        assertThat(upload("UI", "QA_REG_OCT20_R1", 1, "2026-10-20T08:00:00Z",
                scenario("Wallet opens", "PASSED", "wallet", null, "@ROU_RW_005", "@screen-wallet.home"),
                scenario("Add money", "FAILED", "wallet", "TimeoutException waiting for the form"),
                scenario("Login works", "PASSED", "uam", null)).status()).isEqualTo(201);
        assertThat(upload("UI", "QA_REG_OCT21_R1", 2, "2026-10-21T08:00:00Z",
                scenario("Wallet opens", "PASSED", "wallet", null, "@ROU_RW_005", "@screen-wallet.home"),
                scenario("Add money", "PASSED", "wallet", null),
                scenario("Login works", "FAILED", "uam", "Expected 200 but was 500")).status()).isEqualTo(201);
    }

    // ---- security and envelope ----

    @Test
    void everyDashboardEndpointNeedsAToken() {
        for (String path : List.of("/overview", "/filters", "/test-cases", "/test-cases/export", "/test-cases/x", "/failures",
                "/executions/test-sets", "/executive-summary")) {
            assertThat(anonymous("GET", QA + path).status()).as(path).isEqualTo(401);
        }
        assertThat(anonymous("GET", SETS).status()).isEqualTo(401);
        assertThat(anonymous("GET", SETS + "/x").status()).isEqualTo(401);
        assertThat(call("POST", SETS, Map.of(), "{}").status()).isEqualTo(401);
        assertThat(call("PUT", SETS + "/x", Map.of(), "{}").status()).isEqualTo(401);
        assertThat(call("DELETE", SETS + "/x", Map.of(), null).status()).isEqualTo(401);
        assertThat(call("DELETE", QA + "/test-cases/x", Map.of(), null).status()).isEqualTo(401);
        assertThat(call("POST", SETS + "/x/run", Map.of(), "{}").status()).isEqualTo(401);
        assertThat(call("POST", RUNS + "/trigger", Map.of(), "{}").status()).isEqualTo(401);
    }

    // ---- uploads feed the dashboard ----

    @Test
    void anOldStyleUploadStillWorksAndIsTheApiWorkspace() throws Exception {
        Reply r = post(RUNS, json.writeValueAsString(QaTestData.validJson("qa", "job", 1, "PASSED", "FAILED")));
        assertThat(r.status()).isEqualTo(201);
        assertThat(r.object().get("workspace").asText()).isEqualTo("API");
        assertThat(r.object().get("suite").asText()).isEqualTo("SMOKE");
        assertThat(r.object().get("release").asText()).startsWith("QA_SMOKE_");
        assertThat(r.object().get("testSetId").isNull()).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from config_qa_test_case", Long.class)).isEqualTo(2);
    }

    @Test
    void oneBuildMayPublishAUiAndAnApiRunAndTheySharetheRelease() throws Exception {
        Reply ui = upload("UI", null, 7, "2026-10-26T08:00:00Z", scenario("a", "PASSED", "wallet", null));
        Reply api = upload("API", null, 7, "2026-10-26T08:05:00Z", scenario("b", "PASSED", "uam", null));
        assertThat(ui.status()).isEqualTo(201);
        assertThat(api.status()).isEqualTo(201);
        assertThat(ui.object().get("id").asText()).isNotEqualTo(api.object().get("id").asText());
        assertThat(api.object().get("release").asText()).isEqualTo(ui.object().get("release").asText()).isEqualTo("QA_REG_OCT26_R1");
        assertThat(get(RUNS + "?workspace=UI").object().get("totalElements").asInt()).isEqualTo(1);
        assertThat(get(RUNS + "?workspace=API&release=QA_REG_OCT26_R1").object().get("totalElements").asInt()).isEqualTo(1);
        assertThat(get(RUNS + "?suite=REGRESSION").object().get("totalElements").asInt()).isEqualTo(2);
        assertThat(get(RUNS + "?workspace=WEB").status()).isEqualTo(400);
        assertThat(get(RUNS + "?suite=FAST").status()).isEqualTo(400);
    }

    @Test
    void aRepeatUploadDoesNotCountTheRunTwiceInTheTable() throws Exception {
        upload("UI", "R_ONE", 3, "2026-10-26T08:00:00Z", scenario("a", "FAILED", "wallet", "boom"));
        upload("UI", "R_ONE", 3, "2026-10-26T08:00:00Z", scenario("a", "PASSED", "wallet", null));
        JsonNode row = get(QA + "/test-cases?workspace=UI").object().get("items").get(0);
        assertThat(row.get("iteration").asInt()).isEqualTo(1);
        assertThat(row.get("failCount").asInt()).isZero();
        assertThat(row.get("status").asText()).isEqualTo("PASSED");
    }

    // ---- reading ----

    @Test
    void overviewShowsUniqueAndOverallTotalsReleasesAndTrend() throws Exception {
        seedHistory();
        JsonNode unique = get(QA + "/overview?workspace=UI").object();
        assertThat(unique.get("mode").asText()).isEqualTo("unique");
        assertThat(unique.get("totals").get("total").asInt()).isEqualTo(3);
        assertThat(unique.get("totals").get("failed").asInt()).isEqualTo(1);
        assertThat(unique.get("totals").get("passed").asInt()).isEqualTo(2);
        JsonNode overall = get(QA + "/overview?workspace=UI&mode=overall").object();
        assertThat(overall.get("totals").get("total").asInt()).isEqualTo(6);
        assertThat(overall.get("releases").size()).isEqualTo(2);
        assertThat(overall.get("releases").get(0).get("release").asText()).isEqualTo("QA_REG_OCT20_R1");
        assertThat(overall.get("trend").get(0).get("date").asText()).isEqualTo("2026-10-20");
        assertThat(overall.get("volume").get(1).get("cumulativeScenarios").asInt()).isEqualTo(6);
        assertThat(get(QA + "/overview?workspace=UI&from=2026-10-21&to=2026-10-21&mode=overall").object().get("totals").get("total").asInt())
                .isEqualTo(3);
        assertThat(get(QA + "/overview?workspace=API").object().get("totals").get("total").asInt()).isZero();
    }

    @Test
    void badFiltersAre400WithFieldErrors() {
        Reply r = get(QA + "/overview?workspace=WEB&environment=prod&from=soon");
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().toString()).contains("workspace", "environment", "from");
        assertThat(get(QA + "/overview?mode=median").status()).isEqualTo(400);
        assertThat(get(QA + "/test-cases?status=BROKEN").status()).isEqualTo(400);
        assertThat(get(QA + "/failures?suite=FAST").status()).isEqualTo(400);
        assertThat(get(QA + "/filters?workspace=WEB").status()).isEqualTo(400);
    }

    @Test
    void filtersListModulesAndReleases() throws Exception {
        seedHistory();
        JsonNode f = get(QA + "/filters?workspace=UI").object();
        assertThat(f.get("modules").size()).isEqualTo(2);
        assertThat(f.get("releases").get(0).asText()).isEqualTo("QA_REG_OCT21_R1");
        assertThat(f.get("environments").get(0).asText()).isEqualTo("qa");
        assertThat(f.get("suites").size()).isEqualTo(3);
    }

    @Test
    void theTestCaseTableFiltersPagesAndCountsByStatus() throws Exception {
        seedHistory();
        JsonNode all = get(QA + "/test-cases?workspace=UI").object();
        assertThat(all.get("totalElements").asInt()).isEqualTo(3);
        assertThat(all.get("totals").get("passed").asInt()).isEqualTo(2);
        assertThat(all.get("totals").get("failed").asInt()).isEqualTo(1);
        JsonNode failed = get(QA + "/test-cases?workspace=UI&status=FAILED").object();
        assertThat(failed.get("items").size()).isEqualTo(1);
        assertThat(failed.get("items").get(0).get("name").asText()).isEqualTo("Login works");
        assertThat(failed.get("items").get(0).get("failureCategory").asText()).isEqualTo("ASSERTION");
        assertThat(failed.get("totals").get("total").asInt()).isEqualTo(3);
        assertThat(get(QA + "/test-cases?workspace=UI&q=ADD").object().get("totalElements").asInt()).isEqualTo(1);
        assertThat(get(QA + "/test-cases?workspace=UI&q=50%25").object().get("totalElements").asInt()).isZero();
        assertThat(get(QA + "/test-cases?workspace=UI&module=wallet&suite=REGRESSION&environment=qa&release=QA_REG_OCT21_R1")
                .object().get("totalElements").asInt()).isEqualTo(2);
        assertThat(get(QA + "/test-cases?workspace=UI&q=ROU_RW_005").object().get("items").get(0).get("tcId").asText())
                .isEqualTo("ROU_RW_005");
        assertThat(get(QA + "/test-cases?workspace=UI&page=1&size=2").object().get("items").size()).isEqualTo(1);
        assertThat(get(QA + "/test-cases?workspace=UI&size=9999").object().get("size").asInt()).isEqualTo(50);
        assertThat(get(QA + "/test-cases?workspace=UI&from=2026-10-22").object().get("totalElements").asInt()).isZero();
    }

    @Test
    void aTestCaseShowsItsHistoryAndCanBeForgotten() throws Exception {
        seedHistory();
        String id = get(QA + "/test-cases?workspace=UI&q=Login").object().get("items").get(0).get("id").asText();
        JsonNode detail = get(QA + "/test-cases/" + id).object();
        assertThat(detail.get("testCase").get("iteration").asInt()).isEqualTo(2);
        assertThat(detail.get("history").size()).isEqualTo(2);
        assertThat(detail.get("history").get(0).get("status").asText()).isEqualTo("FAILED");
        assertThat(detail.get("history").get(0).get("release").asText()).isEqualTo("QA_REG_OCT21_R1");
        assertThat(send("DELETE", QA + "/test-cases/" + id, null).status()).isEqualTo(200);
        Reply gone = get(QA + "/test-cases/" + id);
        assertThat(gone.status()).isEqualTo(404);
        assertThat(gone.body().get("message").asText()).isEqualTo("QA test case not found");
        assertThat(send("DELETE", QA + "/test-cases/" + id, null).status()).isEqualTo(404);
        assertThat(get(QA + "/test-cases?workspace=UI").object().get("totalElements").asInt()).isEqualTo(2);
    }

    @Test
    void exportIsCsvWithAnAttachmentName() throws Exception {
        seedHistory();
        HttpResponse<String> r = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + QA + "/test-cases/export?workspace=UI&status=FAILED"))
                .header("Authorization", "Bearer " + userToken("viewer-1")).GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.headers().firstValue("Content-Type").orElse("")).startsWith("text/csv");
        assertThat(r.headers().firstValue("Content-Disposition").orElse("")).contains("qa-test-cases.csv");
        String[] lines = r.body().split("\r\n");
        assertThat(lines).hasSize(2);
        assertThat(lines[0]).startsWith("tcId,testKey,name");
        assertThat(lines[1]).contains("\"Login works\"", "\"ASSERTION\"");
    }

    @Test
    void failureAnalysisAndExecutiveSummaryAreAvailable() throws Exception {
        seedHistory();
        JsonNode failures = get(QA + "/failures?workspace=UI").object();
        assertThat(failures.get("totalFailed").asInt()).isEqualTo(1);
        assertThat(failures.get("byCategory").get(0).get("category").asText()).isEqualTo("ASSERTION");
        assertThat(failures.get("flaky").size()).isEqualTo(2);
        JsonNode summary = get(QA + "/executive-summary?workspace=UI").object();
        assertThat(summary.get("release").asText()).isEqualTo("QA_REG_OCT21_R1");
        assertThat(summary.get("previousRelease").get("release").asText()).isEqualTo("QA_REG_OCT20_R1");
        assertThat(summary.get("headline").get(0).asText()).isEqualTo("FAILURES_SAME");
        assertThat(get(QA + "/executive-summary?workspace=API").object().get("headline").get(0).asText()).isEqualTo("NO_RUNS");
    }

    // ---- test sets ----

    private static String setBody(String name, Long version) {
        return "{\"name\":\"" + name + "\",\"workspace\":\"UI\",\"suite\":\"SMOKE\",\"tagExpression\":\"@smoke\","
                + "\"description\":\"d\"" + (version == null ? "" : ",\"version\":" + version) + "}";
    }

    @Test
    void testSetsCanBeCreatedChangedAndDeleted() {
        Reply created = post(SETS, setBody("Wallet smoke", null));
        assertThat(created.status()).isEqualTo(201);
        String id = created.object().get("id").asText();
        assertThat(created.object().get("createdBy").asText()).isEqualTo("qa-admin-1");
        assertThat(created.object().get("version").asLong()).isZero();
        assertThat(get(SETS).object().size()).isEqualTo(1);
        assertThat(get(SETS + "/" + id).object().get("name").asText()).isEqualTo("Wallet smoke");

        assertThat(post(SETS, setBody("Wallet smoke", null)).status()).isEqualTo(409);

        Reply changed = send("PUT", SETS + "/" + id, setBody("Wallet smoke 2", 0L));
        assertThat(changed.status()).isEqualTo(200);
        assertThat(changed.object().get("version").asLong()).isEqualTo(1);
        Reply stale = send("PUT", SETS + "/" + id, setBody("Wallet smoke 3", 0L));
        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.body().get("message").asText()).contains("changed by someone else");
        assertThat(send("PUT", SETS + "/" + id, setBody("Wallet smoke 3", null)).status()).isEqualTo(400);
        assertThat(send("PUT", SETS + "/missing", setBody("Name", 0L)).status()).isEqualTo(404);

        assertThat(send("DELETE", SETS + "/" + id, null).status()).isEqualTo(200);
        assertThat(send("DELETE", SETS + "/" + id, null).status()).isEqualTo(404);
        assertThat(get(SETS + "/" + id).status()).isEqualTo(404);
    }

    @Test
    void aBadTestSetIs400() {
        Reply r = post(SETS, "{\"name\":\"ab\",\"workspace\":\"WEB\",\"suite\":\"FAST\",\"tagExpression\":\"x; y\"}");
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().toString()).contains("name", "workspace", "suite", "tagExpression");
        assertThat(post(SETS, "not json").status()).isEqualTo(400);
        assertThat(post(SETS, "[]").status()).isEqualTo(400);
    }

    @Test
    void executionsListTestSetsWithTheirNewestRun() throws Exception {
        String id = post(SETS, setBody("Wallet smoke", null)).object().get("id").asText();
        post(SETS, setBody("Never run", null));
        Map<String, Object> run = new LinkedHashMap<>();
        run.put("environment", "qa");
        run.put("tags", "@smoke");
        run.put("jenkinsJob", "qa-job");
        run.put("jenkinsBuildNumber", 9);
        run.put("startedAt", "2026-10-26T08:00:00Z");
        run.put("durationMs", 1);
        run.put("workspace", "UI");
        run.put("testSetId", id);
        run.put("scenarios", List.of(scenario("a", "FAILED", "wallet", "boom")));
        assertThat(post(RUNS, json.writeValueAsString(run)).status()).isEqualTo(201);
        JsonNode executions = get(QA + "/executions/test-sets").object();
        assertThat(executions.size()).isEqualTo(2);
        assertThat(executions.get(0).get("name").asText()).isEqualTo("Never run");
        assertThat(executions.get(0).get("lastRun").isNull()).isTrue();
        assertThat(executions.get(1).get("lastRun").get("jenkinsBuildNumber").asInt()).isEqualTo(9);
        assertThat(executions.get(1).get("totals").get("failed").asInt()).isEqualTo(1);
    }

    // ---- starting runs ----

    @Test
    void startingARunIs503WhileItIsSwitchedOffAndNothingIsStored() {
        String id = post(SETS, setBody("Wallet smoke", null)).object().get("id").asText();
        Reply run = post(SETS + "/" + id + "/run", "{\"environment\":\"qa\"}");
        assertThat(run.status()).isEqualTo(503);
        assertThat(run.body().get("message").asText()).isEqualTo("Starting QA runs from the portal is not switched on");
        Reply trigger = post(RUNS + "/trigger", "{\"workspace\":\"UI\",\"suite\":\"SMOKE\",\"environment\":\"qa\",\"tagExpression\":\"@smoke\"}");
        assertThat(trigger.status()).isEqualTo(503);
        assertThat(jdbc.queryForObject("select count(*) from config_qa_run", Long.class)).isZero();
    }

    @Test
    void startingARunInLiveOrWithABadExpressionIs400BeforeAnythingElse() {
        String id = post(SETS, setBody("Wallet smoke", null)).object().get("id").asText();
        assertThat(post(SETS + "/" + id + "/run", "{\"environment\":\"live\"}").status()).isEqualTo(400);
        assertThat(post(SETS + "/missing/run", "{\"environment\":\"qa\"}").status()).isEqualTo(404);
        assertThat(post(RUNS + "/trigger", "{\"workspace\":\"UI\",\"suite\":\"SMOKE\",\"environment\":\"production\",\"tagExpression\":\"@a\"}")
                .status()).isEqualTo(400);
        assertThat(post(RUNS + "/trigger", "{\"workspace\":\"UI\",\"suite\":\"SMOKE\",\"environment\":\"qa\",\"tagExpression\":\"@a; reboot\"}")
                .status()).isEqualTo(400);
        assertThat(post(RUNS + "/trigger", "nonsense").status()).isEqualTo(400);
    }

    // ---- the report link ----

    private Map<String, Object> runWithReport(int build, Object reportUrl, String testSetId) {
        Map<String, Object> run = new LinkedHashMap<>();
        run.put("environment", "qa");
        run.put("tags", "@regression");
        run.put("jenkinsJob", "qa-job");
        run.put("jenkinsBuildNumber", build);
        run.put("startedAt", "2026-10-26T08:00:00Z");
        run.put("durationMs", 1);
        run.put("workspace", "UI");
        if (reportUrl != null) {
            run.put("reportUrl", reportUrl);
        }
        if (testSetId != null) {
            run.put("testSetId", testSetId);
        }
        run.put("scenarios", List.of(scenario("a", "FAILED", "wallet", "boom")));
        return run;
    }

    @Test
    void theReportAddressTravelsFromTheUploadToEveryView() throws Exception {
        String setId = post(SETS, setBody("Wallet", null)).object().get("id").asText();
        String report = "https://reports.example/allure/21/index.html";
        Reply created = post(RUNS, json.writeValueAsString(runWithReport(21, report, setId)));
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.object().get("reportUrl").asText()).isEqualTo(report);
        String id = created.object().get("id").asText();
        assertThat(get(RUNS + "/" + id).object().get("reportUrl").asText()).isEqualTo(report);
        assertThat(get(RUNS).object().get("content").get(0).get("reportUrl").asText()).isEqualTo(report);
        JsonNode row = get(QA + "/test-cases?workspace=UI").object().get("items").get(0);
        assertThat(row.get("reportUrl").asText()).isEqualTo(report);
        JsonNode detail = get(QA + "/test-cases/" + row.get("id").asText()).object();
        assertThat(detail.get("testCase").get("reportUrl").asText()).isEqualTo(report);
        assertThat(detail.get("history").get(0).get("reportUrl").asText()).isEqualTo(report);
        assertThat(get(QA + "/executions/test-sets").object().get(0).get("lastRun").get("reportUrl").asText()).isEqualTo(report);
    }

    @Test
    void aRunWithoutAReportAddressShowsNull() throws Exception {
        Reply created = post(RUNS, json.writeValueAsString(runWithReport(22, null, null)));
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.object().get("reportUrl").isNull()).isTrue();
        assertThat(get(QA + "/test-cases?workspace=UI").object().get("items").get(0).get("reportUrl").isNull()).isTrue();
    }

    @Test
    void aRepeatUploadWithoutTheAddressKeepsIt() throws Exception {
        String report = "https://reports.example/allure/23/";
        post(RUNS, json.writeValueAsString(runWithReport(23, report, null)));
        Reply again = post(RUNS, json.writeValueAsString(runWithReport(23, null, null)));
        assertThat(again.status()).isEqualTo(201);
        assertThat(again.object().get("reportUrl").asText()).isEqualTo(report);
        assertThat(jdbc.queryForObject("select report_url from config_qa_run", String.class)).isEqualTo(report);
    }

    @Test
    void aBadReportAddressIs400WithTheFieldName() throws Exception {
        for (Object bad : new Object[] {"javascript:alert(1)", "ftp://reports.example/a", "/relative/path", "https://reports.example/" + "x".repeat(500), 42}) {
            Reply r = post(RUNS, json.writeValueAsString(runWithReport(24, bad, null)));
            assertThat(r.status()).as(String.valueOf(bad)).isEqualTo(400);
        }
        Reply r = post(RUNS, json.writeValueAsString(runWithReport(24, "ftp://reports.example/a", null)));
        assertThat(r.body().get("responseObject").get(0).get("field").asText()).isEqualTo("reportUrl");
        assertThat(jdbc.queryForObject("select count(*) from config_qa_run", Long.class)).isZero();
    }
}
