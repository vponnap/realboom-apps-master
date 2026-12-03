package com.railcab.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.railcab.config.changerequest.CanonicalJson;
import com.railcab.configtest.support.ConfigIntegrationTest;

/**
 * Whole-application HTTP tests with real JWTs: security wiring of the three chains, the admin API, the internal
 * API (resolve, changes feed, apply callback) and the public endpoints (city, date and audience filtering).
 */
class ApiHttpTest extends ConfigIntegrationTest {

    private static final String BASE = "/api/v1/config";

    // ------------------------------------------------------------------ security

    @Test
    void adminEndpointsRejectMissingOrBadTokens() {
        assertThat(anonymous("GET", BASE + "/settings").status()).isEqualTo(401);
        assertThat(anonymous("GET", BASE + "/cities").status()).isEqualTo(401);
        assertThat(anonymous("GET", BASE + "/banners").status()).isEqualTo(401);
        assertThat(call("PUT", BASE + "/settings/t.lowInt", Map.of(), "{}").status()).isEqualTo(401);
        String forged = token("another-secret-another-secret-another-secret-1", "u1", "USER");
        assertThat(call("GET", BASE + "/settings", Map.of("Authorization", "Bearer " + forged), null).status()).isEqualTo(401);
        assertThat(call("GET", BASE + "/settings", Map.of("Authorization", "Bearer " + userToken("u1")), null).status()).isEqualTo(200);
    }

    @Test
    void aServiceTokenIsNotAcceptedOnTheAdminApi() {
        assertThat(call("GET", BASE + "/settings", Map.of("Authorization", "Bearer " + serviceToken()), null).status()).isEqualTo(401);
        assertThat(call("GET", BASE + "/settings", Map.of("X-Rider-Service-Token", SERVICE_TOKEN), null).status()).isEqualTo(401);
    }

    @Test
    void internalEndpointsRejectMissingOrInvalidServiceCredentials() {
        String path = BASE + "/internal/resolve";
        assertThat(anonymous("GET", path).status()).isEqualTo(401);
        assertThat(call("GET", path, Map.of("X-Rider-Service-Token", "wrong"), null).status()).isEqualTo(401);
        // an end-user token, whatever its roles, never reaches the internal API
        assertThat(call("GET", path, Map.of("Authorization", "Bearer " + userToken("u1")), null).status()).isEqualTo(401);
        assertThat(call("GET", path, Map.of("Authorization", "Bearer "
                + token("another-secret-another-secret-another-secret-1", "svc", "SERVICE")), null).status()).isEqualTo(401);
        assertThat(anonymous("GET", BASE + "/internal/changes").status()).isEqualTo(401);
        assertThat(call("POST", BASE + "/internal/changes/apply", Map.of(), "{}").status()).isEqualTo(401);

        assertThat(internal("GET", path, null).status()).isEqualTo(200);
        assertThat(call("GET", path, Map.of("Authorization", "Bearer " + serviceToken()), null).status()).isEqualTo(200);
    }

    @Test
    void publicEndpointsNeedNoTokenAndAreCacheable() {
        Reply r = anonymous("GET", BASE + "/public/banners");
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.headers().firstValue("Cache-Control")).hasValueSatisfying(v -> assertThat(v).contains("max-age=60"));
        assertThat(anonymous("GET", BASE + "/public/faqs").status()).isEqualTo(200);
        assertThat(anonymous("GET", BASE + "/public/app-version?app=CUSTOMER&platform=ANDROID").status()).isEqualTo(200);
        assertThat(anonymous("POST", BASE + "/public/banners").status()).isEqualTo(401);
    }

    // ------------------------------------------------------------------ admin settings

    @Test
    void aLowRiskPutAppliesAndTheListShowsIt() {
        Reply put = admin("PUT", BASE + "/settings/t.lowInt", "{\"scope\":\"GLOBAL\",\"value\":25,\"reason\":\"tune\"}");
        assertThat(put.status()).isEqualTo(200);
        assertThat(put.object().get("status").asText()).isEqualTo("APPLIED");
        assertThat(put.object().get("version").asLong()).isEqualTo(1);

        Reply city = admin("PUT", BASE + "/settings/t.lowInt", "{\"scope\":\"CITY\",\"cityCode\":\"blr\",\"value\":\"40\",\"reason\":\"busy\"}");
        assertThat(city.status()).isEqualTo(200);

        Reply detail = admin("GET", BASE + "/settings/t.lowInt", null);
        assertThat(detail.object().get("globalValue").get("value").asText()).isEqualTo("25");
        assertThat(detail.object().get("cityOverrides").get(0).get("cityCode").asText()).isEqualTo("BLR");

        Reply list = admin("GET", BASE + "/settings?risk=LOW&q=int", null);
        assertThat(list.object().get("content").size()).isEqualTo(1);
        assertThat(list.object().get("content").get(0).get("cityOverrideCount").asInt()).isEqualTo(1);

        Reply del = admin("DELETE", BASE + "/settings/t.lowInt/cities/BLR?reason=done", null);
        assertThat(del.status()).isEqualTo(200);
        assertThat(admin("DELETE", BASE + "/settings/t.lowInt/cities/BLR", null).status()).isEqualTo(400);

        Reply history = admin("GET", BASE + "/settings/t.lowInt/history", null);
        assertThat(history.object().get("totalElements").asInt()).isEqualTo(3);

        Reply rollback = admin("POST", BASE + "/settings/t.lowInt/rollback", "{\"scope\":\"GLOBAL\",\"toVersion\":0,\"reason\":\"undo\"}");
        assertThat(rollback.status()).isEqualTo(200);
        assertThat(internal("GET", BASE + "/internal/resolve?keys=t.lowInt", null).object().get("values").get("t.lowInt")
                .get("source").asText()).isEqualTo("DEFAULT");
    }

    @Test
    void validationErrorsAre400WithAMessage() {
        Reply r = admin("PUT", BASE + "/settings/t.lowInt", "{\"scope\":\"GLOBAL\",\"value\":9999,\"reason\":\"x\"}");
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().get("message").asText()).contains("above the maximum");
        assertThat(admin("PUT", BASE + "/settings/t.lowInt", "{\"scope\":\"GLOBAL\",\"value\":5}").status()).isEqualTo(400);
        assertThat(admin("PUT", BASE + "/settings/t.flag", "{\"scope\":\"CITY\",\"cityCode\":\"BLR\",\"value\":true,\"reason\":\"x\"}").status()).isEqualTo(400);
        assertThat(admin("PUT", BASE + "/settings/no.such", "{\"scope\":\"GLOBAL\",\"value\":1,\"reason\":\"x\"}").status()).isEqualTo(404);
        assertThat(admin("GET", BASE + "/settings?risk=BOGUS", null).status()).isEqualTo(400);
    }

    @Test
    void aHighRiskPutReturns202AndTheValueChangesOnlyWhenTheCallbackArrives() throws Exception {
        Reply put = admin("PUT", BASE + "/settings/t.highInt", "{\"scope\":\"GLOBAL\",\"value\":8,\"reason\":\"raise\"}");
        assertThat(put.status()).isEqualTo(202);
        assertThat(put.object().get("status").asText()).isEqualTo("PENDING_APPROVAL");
        String crId = put.object().get("changeRequestId").asText();
        assertThat(crId).isEqualTo("cr-1");
        assertThat(workflow.last().bearerToken()).isNotBlank();
        assertThat(internal("GET", BASE + "/internal/resolve?keys=t.highInt", null).object().get("values").get("t.highInt")
                .get("value").asText()).isEqualTo("5");

        var sub = workflow.last().submission();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("changeRequestId", crId);
        payload.put("subjectType", sub.subjectType());
        payload.put("subjectId", sub.subjectId());
        payload.put("before", sub.before());
        payload.put("after", sub.after());
        payload.put("beforeHash", CanonicalJson.sha256(json.valueToTree(sub.before())));
        payload.put("approvedBy", "checker-1");
        String body = json.writeValueAsString(payload);

        // the callback authenticates with the SERVICE bearer token Workflow mints
        Reply applied = call("POST", BASE + "/internal/changes/apply",
                Map.of("Authorization", "Bearer " + serviceToken()), body);
        assertThat(applied.status()).isEqualTo(200);
        assertThat(internal("GET", BASE + "/internal/resolve?keys=t.highInt", null).object().get("values").get("t.highInt")
                .get("value").asText()).isEqualTo("8");
        assertThat(internal("POST", BASE + "/internal/changes/apply", body).status()).isEqualTo(200); // idempotent

        // a second request built on the old state is stale -> 409
        payload.put("changeRequestId", "cr-other");
        assertThat(internal("POST", BASE + "/internal/changes/apply", json.writeValueAsString(payload)).status()).isEqualTo(409);

        Reply changes = internal("GET", BASE + "/internal/changes?since=0", null);
        assertThat(changes.object().get("changes").size()).isEqualTo(1);
        assertThat(changes.object().get("changes").get(0).get("key").asText()).isEqualTo("t.highInt");
    }

    @Test
    void whenWorkflowIsDownAHighRiskPutIs503() {
        workflow.setUnavailable(true);
        assertThat(admin("PUT", BASE + "/settings/t.highInt", "{\"scope\":\"GLOBAL\",\"value\":8,\"reason\":\"raise\"}").status()).isEqualTo(503);
        assertThat(internal("GET", BASE + "/internal/resolve?keys=t.highInt", null).object().get("values").get("t.highInt")
                .get("value").asText()).isEqualTo("5");
    }

    @Test
    void internalResolveForACityAndKeyList() {
        admin("PUT", BASE + "/settings/t.lowInt", "{\"scope\":\"GLOBAL\",\"value\":20,\"reason\":\"a\"}");
        admin("PUT", BASE + "/settings/t.lowInt", "{\"scope\":\"CITY\",\"cityCode\":\"DEL\",\"value\":30,\"reason\":\"b\"}");

        Reply r = internal("GET", BASE + "/internal/resolve?city=del&keys=t.lowInt,t.flag,nope", null);
        var values = r.object().get("values");
        assertThat(values.get("t.lowInt").get("value").asText()).isEqualTo("30");
        assertThat(values.get("t.lowInt").get("source").asText()).isEqualTo("CITY");
        assertThat(values.get("t.lowInt").get("type").asText()).isEqualTo("INT");
        assertThat(values.get("t.flag").get("source").asText()).isEqualTo("DEFAULT");
        assertThat(r.object().get("version").asLong()).isEqualTo(2);
        assertThat(r.object().get("unknownKeys").get(0).asText()).isEqualTo("nope");
    }

    // ------------------------------------------------------------------ cities

    @Test
    void cityMasterCrud() {
        assertThat(admin("POST", BASE + "/cities", "{\"code\":\"mum\",\"name\":\"Mumbai\",\"timezone\":\"Asia/Kolkata\"}").status()).isEqualTo(201);
        assertThat(admin("POST", BASE + "/cities", "{\"code\":\"MUM\",\"name\":\"Mumbai\",\"timezone\":\"Asia/Kolkata\"}").status()).isEqualTo(409);
        assertThat(admin("POST", BASE + "/cities", "{\"code\":\"XX1\",\"name\":\"X\",\"timezone\":\"Mars/Base\"}").status()).isEqualTo(400);
        assertThat(admin("PATCH", BASE + "/cities/MUM", "{\"name\":\"Mumbai City\"}").object().get("name").asText()).isEqualTo("Mumbai City");
        assertThat(admin("PATCH", BASE + "/cities/MUM/deactivate", null).object().get("active").asBoolean()).isFalse();
        assertThat(admin("GET", BASE + "/cities?activeOnly=true", null).object().size()).isEqualTo(2);
        assertThat(admin("GET", BASE + "/cities/NOPE", null).status()).isEqualTo(404);
    }

    // ------------------------------------------------------------------ public content

    private void banner(String title, String extra) {
        Reply r = admin("POST", BASE + "/banners", "{\"title\":\"" + title + "\",\"imageUrl\":\"https://img/x.png\"" + extra + "}");
        assertThat(r.status()).as(title).isEqualTo(201);
    }

    @Test
    void publicBannersFilterByCityDateAndAudience() {
        banner("all", "");
        banner("blr only", ",\"cityCode\":\"BLR\"");
        banner("drivers", ",\"audience\":\"DRIVER\"");
        banner("future", ",\"startsAt\":\"2026-10-07T00:00:00Z\"");
        banner("expired", ",\"endsAt\":\"2026-10-06T09:00:00Z\"");
        banner("inactive", ",\"active\":false");
        banner("hindi", ",\"language\":\"hi\"");
        banner("current window", ",\"startsAt\":\"2026-10-01T00:00:00Z\",\"endsAt\":\"2026-10-31T00:00:00Z\",\"displayOrder\":-1");

        assertThat(titles(anonymous("GET", BASE + "/public/banners"))).containsExactly("current window", "all");
        assertThat(titles(anonymous("GET", BASE + "/public/banners?city=blr"))).containsExactly("current window", "all", "blr only");
        assertThat(titles(anonymous("GET", BASE + "/public/banners?city=DEL"))).containsExactly("current window", "all");
        assertThat(titles(anonymous("GET", BASE + "/public/banners?audience=driver"))).containsExactly("current window", "all", "drivers");
        assertThat(titles(anonymous("GET", BASE + "/public/banners?language=hi"))).containsExactly("current window", "all", "hindi");

        clock.set(java.time.Instant.parse("2026-10-07T12:00:00Z"));
        assertThat(titles(anonymous("GET", BASE + "/public/banners"))).containsExactly("current window", "all", "future");
    }

    private java.util.List<String> titles(Reply r) {
        java.util.List<String> out = new java.util.ArrayList<>();
        r.object().forEach(n -> out.add(n.get("title").asText()));
        return out;
    }

    @Test
    void publicFaqsFilterByCityAudienceAndLanguage() {
        faq("q-all", "");
        faq("q-blr", ",\"cityCode\":\"BLR\"");
        faq("q-driver", ",\"audience\":\"DRIVER\"");
        faq("q-hindi", ",\"language\":\"hi\"");
        faq("q-off", ",\"active\":false");

        assertThat(questions(anonymous("GET", BASE + "/public/faqs"))).containsExactly("q-all");
        assertThat(questions(anonymous("GET", BASE + "/public/faqs?city=BLR&audience=DRIVER")))
                .containsExactly("q-all", "q-blr", "q-driver");
        assertThat(questions(anonymous("GET", BASE + "/public/faqs?language=hi"))).containsExactly("q-hindi");
    }

    private void faq(String q, String extra) {
        assertThat(admin("POST", BASE + "/faqs", "{\"question\":\"" + q + "\",\"answer\":\"a\"" + extra + "}").status()).isEqualTo(201);
    }

    private java.util.List<String> questions(Reply r) {
        java.util.List<String> out = new java.util.ArrayList<>();
        r.object().forEach(n -> out.add(n.get("question").asText()));
        return out;
    }

    @Test
    void publicAppVersionComputesForceUpdateAgainstTheCurrentVersion() {
        admin("POST", BASE + "/app-versions", "{\"app\":\"customer\",\"platform\":\"android\",\"minVersion\":\"2.0.0\",\"latestVersion\":\"2.4.1\",\"message\":\"Please update\"}");
        admin("POST", BASE + "/app-versions", "{\"app\":\"CUSTOMER\",\"platform\":\"ANDROID\",\"minVersion\":\"2.2.0\",\"latestVersion\":\"2.4.1\",\"cityCode\":\"BLR\"}");
        admin("POST", BASE + "/app-versions", "{\"app\":\"DRIVER\",\"platform\":\"ANDROID\",\"minVersion\":\"1.0.0\",\"latestVersion\":\"1.5.0\",\"forceUpdate\":true}");

        var all = anonymous("GET", BASE + "/public/app-version?app=CUSTOMER&platform=ANDROID").object();
        assertThat(all.get("minVersion").asText()).isEqualTo("2.0.0");
        assertThat(all.get("latestVersion").asText()).isEqualTo("2.4.1");
        assertThat(all.get("forceUpdate").asBoolean()).isFalse();

        assertThat(anonymous("GET", BASE + "/public/app-version?app=CUSTOMER&platform=ANDROID&current=1.9.9").object()
                .get("forceUpdate").asBoolean()).isTrue();
        var ok = anonymous("GET", BASE + "/public/app-version?app=CUSTOMER&platform=ANDROID&current=2.0.0").object();
        assertThat(ok.get("forceUpdate").asBoolean()).isFalse();
        assertThat(ok.get("updateAvailable").asBoolean()).isTrue();
        // the city-specific row wins for its city
        assertThat(anonymous("GET", BASE + "/public/app-version?app=CUSTOMER&platform=ANDROID&city=BLR&current=2.1.0").object()
                .get("forceUpdate").asBoolean()).isTrue();
        // forceUpdate flag forces anyone below latest
        assertThat(anonymous("GET", BASE + "/public/app-version?app=DRIVER&platform=ANDROID&current=1.4.0").object()
                .get("forceUpdate").asBoolean()).isTrue();
        assertThat(anonymous("GET", BASE + "/public/app-version?app=DRIVER&platform=ANDROID&current=1.5.0").object()
                .get("forceUpdate").asBoolean()).isFalse();
        assertThat(anonymous("GET", BASE + "/public/app-version?app=CUSTOMER&platform=windows").status()).isEqualTo(400);
        assertThat(anonymous("GET", BASE + "/public/app-version?platform=ANDROID").status()).isEqualTo(400);
    }

    @Test
    void contentCrudIsStampedAndPaged() {
        Reply created = admin("POST", BASE + "/banners", "{\"title\":\"Diwali\",\"imageUrl\":\"/img/d.png\",\"displayOrder\":2}");
        long id = created.object().get("id").asLong();
        assertThat(created.object().get("createdBy").asText()).isEqualTo("admin-1");
        Reply updated = admin("PUT", BASE + "/banners/" + id, "{\"title\":\"Diwali 2\",\"imageUrl\":\"/img/d2.png\"}");
        assertThat(updated.object().get("title").asText()).isEqualTo("Diwali 2");
        assertThat(updated.object().get("updatedBy").asText()).isEqualTo("admin-1");
        assertThat(admin("GET", BASE + "/banners?q=diwali&pageSize=1", null).object().get("totalElements").asInt()).isEqualTo(1);
        assertThat(admin("POST", BASE + "/banners", "{\"title\":\"x\",\"imageUrl\":\"javascript:alert(1)\"}").status()).isEqualTo(400);
        assertThat(admin("POST", BASE + "/banners", "{\"title\":\"x\",\"imageUrl\":\"/a.png\",\"startsAt\":\"2026-02-01T00:00:00Z\",\"endsAt\":\"2026-01-01T00:00:00Z\"}").status()).isEqualTo(400);
        assertThat(admin("DELETE", BASE + "/banners/" + id, null).status()).isEqualTo(200);
        assertThat(admin("GET", BASE + "/banners/" + id, null).status()).isEqualTo(404);
    }
}
