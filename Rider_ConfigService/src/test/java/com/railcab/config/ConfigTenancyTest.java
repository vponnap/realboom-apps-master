package com.railcab.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.railcab.config.changerequest.CanonicalJson;
import com.railcab.config.changerequest.ChangeRequestApplyService;
import com.railcab.config.city.dto.CityRequests.CreateCityRequest;
import com.railcab.config.common.ConfigException;
import com.railcab.config.content.appversion.AppVersionDtos.AppVersionRequest;
import com.railcab.config.content.appversion.AppVersionService;
import com.railcab.config.content.banner.BannerDtos.BannerRequest;
import com.railcab.config.content.banner.BannerService;
import com.railcab.config.content.faq.FaqDtos.FaqRequest;
import com.railcab.config.content.faq.FaqService;
import com.railcab.config.security.AuthPrincipal;
import com.railcab.config.setting.ChangeModels.ChangeOutcome;
import com.railcab.config.setting.ScheduledActivationService;
import com.railcab.config.setting.SettingChangeService;
import com.railcab.config.setting.SettingQueryService;
import com.railcab.config.setting.SettingResolver;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.configtest.support.ConfigIntegrationTest;
import com.railcab.configtest.support.FakeChangeRequestGateway.Call;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Organization separation of configuration and content: an organization's own row wins over the shared row, shared
 * rows serve everyone else, one organization never sees or changes another's, and shared rows can only be changed
 * by a caller without an organization.
 */
class ConfigTenancyTest extends ConfigIntegrationTest {

    @Autowired
    private SettingChangeService changes;
    @Autowired
    private SettingResolver resolver;
    @Autowired
    private SettingQueryService queries;
    @Autowired
    private ScheduledActivationService activation;
    @Autowired
    private ChangeRequestApplyService apply;
    @Autowired
    private BannerService banners;
    @Autowired
    private FaqService faqs;
    @Autowired
    private AppVersionService versions;

    @AfterEach
    void clearCaller() {
        SecurityContextHolder.clearContext();
    }

    private static void callerIs(String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("admin-1", tenantId, false), null, List.of()));
    }

    private static void serviceIs(String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("internal-service", tenantId, true), null, List.of()));
    }

    private String value(String key, String city) {
        return resolver.resolveOne(key, city).value();
    }

    // ------------------------------------------------------------------ settings

    @Test
    void anOrganizationsOwnValueWinsAndEveryoneElseGetsTheSharedValue() {
        callerIs(null);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "shared", null, ADMIN);
        callerIs("org-a");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "40", "org a", null, ADMIN);

        callerIs("org-a");
        assertThat(value("t.lowInt", null)).isEqualTo("40");
        callerIs("org-b");
        assertThat(value("t.lowInt", null)).isEqualTo("20");
        callerIs(null);
        assertThat(value("t.lowInt", null)).isEqualTo("20");
        serviceIs("org-a");
        assertThat(value("t.lowInt", null)).isEqualTo("40");
        serviceIs(null);
        assertThat(value("t.lowInt", null)).isEqualTo("20");
    }

    @Test
    void anOrganizationWritesNeverTouchTheSharedRowOrAnotherOrganizationsRow() {
        callerIs(null);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "shared", null, ADMIN);
        callerIs("org-a");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "40", "org a", null, ADMIN);
        callerIs("org-b");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "60", "org b", null, ADMIN);

        assertThat(jdbc.queryForList("select tenant_id, value from config_value where setting_key = 't.lowInt' order by tenant_id nulls first"))
                .extracting(r -> r.get("tenant_id") + "=" + r.get("value"))
                .containsExactly("null=20", "org-a=40", "org-b=60");
        callerIs("org-a");
        assertThat(value("t.lowInt", null)).isEqualTo("40");
        callerIs("org-b");
        assertThat(value("t.lowInt", null)).isEqualTo("60");
    }

    @Test
    void anOrganizationCannotRemoveTheSharedValueItDoesNotOwn() {
        callerIs(null);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "shared", null, ADMIN);
        callerIs("org-a");

        assertThatThrownBy(() -> changes.remove("t.lowInt", ScopeType.GLOBAL, null, "try", ADMIN))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getMessage()).contains("no stored global value"));
        callerIs(null);
        assertThat(value("t.lowInt", null)).isEqualTo("20");
    }

    @Test
    void removingTheOrganizationsOverrideFallsBackToTheSharedValue() {
        callerIs(null);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "shared", null, ADMIN);
        callerIs("org-a");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "40", "org a", null, ADMIN);

        changes.remove("t.lowInt", ScopeType.GLOBAL, null, "back to default", ADMIN);

        assertThat(value("t.lowInt", null)).isEqualTo("20");
    }

    @Test
    void cityPrecedenceIsOwnCityThenOwnGlobalThenSharedCityThenSharedGlobal() {
        callerIs(null);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "shared", null, ADMIN);
        changes.set("t.lowInt", ScopeType.CITY, "BLR", "25", "shared city", null, ADMIN);
        callerIs("org-a");
        assertThat(value("t.lowInt", "BLR")).isEqualTo("25");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "40", "own global", null, ADMIN);
        assertThat(value("t.lowInt", "BLR")).isEqualTo("40");
        changes.set("t.lowInt", ScopeType.CITY, "BLR", "45", "own city", null, ADMIN);
        assertThat(value("t.lowInt", "BLR")).isEqualTo("45");
        assertThat(value("t.lowInt", "DEL")).isEqualTo("40");

        callerIs("org-b");
        assertThat(value("t.lowInt", "BLR")).isEqualTo("25");
        callerIs(null);
        assertThat(value("t.lowInt", "BLR")).isEqualTo("25");
    }

    @Test
    void adminViewsAndHistoryShowOwnPlusSharedOnly() {
        callerIs(null);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "shared", null, ADMIN);
        callerIs("org-a");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "40", "org a", null, ADMIN);
        callerIs("org-b");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "60", "org b", null, ADMIN);

        callerIs("org-a");
        assertThat(queries.detail("t.lowInt").globalValue().value()).isEqualTo("40");
        assertThat(queries.history("t.lowInt", null, null, 0, 20).content()).extracting("newValue").containsExactlyInAnyOrder("20", "40");
        callerIs("org-b");
        assertThat(queries.detail("t.lowInt").globalValue().value()).isEqualTo("60");
        assertThat(queries.history("t.lowInt", null, null, 0, 20).content()).extracting("newValue").containsExactlyInAnyOrder("20", "60");
        callerIs(null);
        assertThat(queries.detail("t.lowInt").globalValue().value()).isEqualTo("20");
        assertThat(queries.history("t.lowInt", null, null, 0, 20).content()).extracting("newValue").containsExactly("20");
    }

    @Test
    void aRollbackCanOnlyUseTheCallersOwnHistory() {
        callerIs("org-a");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "40", "a1", null, ADMIN);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "50", "a2", null, ADMIN);
        callerIs("org-b");
        Long ownerAHistoryId = jdbc.queryForObject("select min(id) from config_value_history where tenant_id = 'org-a'", Long.class);

        assertThatThrownBy(() -> changes.rollback("t.lowInt", ScopeType.GLOBAL, null, null, ownerAHistoryId, "steal", ADMIN))
                .isInstanceOf(ConfigException.class);
        callerIs("org-a");
        ChangeOutcome rolled = changes.rollback("t.lowInt", ScopeType.GLOBAL, null, null, ownerAHistoryId, "undo", ADMIN);
        assertThat(rolled.status()).isEqualTo(ChangeOutcome.Status.APPLIED);
        assertThat(value("t.lowInt", null)).isEqualTo("40");
    }

    @Test
    void aScheduledChangeOfAnOrganizationActivatesOnItsOwnRow() {
        callerIs(null);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "shared", null, ADMIN);
        callerIs("org-a");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "40", "org a", null, ADMIN);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "50", "later", clock.instant().plus(Duration.ofHours(1)), ADMIN);
        SecurityContextHolder.clearContext();

        clock.advance(Duration.ofHours(2));
        assertThat(activation.activateDue()).isEqualTo(1);

        callerIs("org-a");
        assertThat(value("t.lowInt", null)).isEqualTo("50");
        callerIs("org-b");
        assertThat(value("t.lowInt", null)).isEqualTo("20");
        assertThat(jdbc.queryForObject("select tenant_id from config_value_history where action = 'SCHEDULED_ACTIVATED'", String.class))
                .isEqualTo("org-a");
    }

    @Test
    void aHighRiskChangeOfAnOrganizationIsApprovedAndAppliedToItsOwnRowOnly() throws Exception {
        callerIs(null);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "shared", null, ADMIN);
        callerIs("org-a");
        changes.set("t.highInt", ScopeType.GLOBAL, null, "7", "raise", null, ADMIN);
        Call call = workflow.last();
        assertThat(call.submission().after()).containsEntry("tenantId", "org-a");
        SecurityContextHolder.clearContext();

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("changeRequestId", call.id());
        payload.put("subjectType", call.submission().subjectType());
        payload.put("subjectId", call.submission().subjectId());
        payload.put("before", call.submission().before());
        payload.put("after", call.submission().after());
        payload.put("beforeHash", CanonicalJson.sha256(json.valueToTree(call.submission().before())));
        payload.put("approvedBy", "checker-9");
        ChangeOutcome outcome = apply.apply(json.writeValueAsString(payload));

        assertThat(outcome.status()).isEqualTo(ChangeOutcome.Status.APPLIED);
        callerIs("org-a");
        assertThat(value("t.highInt", null)).isEqualTo("7");
        callerIs("org-b");
        assertThat(value("t.highInt", null)).isEqualTo("5");
        assertThat(jdbc.queryForObject("select tenant_id from config_value where setting_key = 't.highInt'", String.class)).isEqualTo("org-a");
    }

    // ------------------------------------------------------------------ HTTP callers

    private static String tokenWithTenant(String tenantId) {
        SecretKey key = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder().subject("admin-1").claim("role", "USER").claim("tenantId", tenantId)
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();
    }

    @Test
    void theServiceTokenCallerResolvesForTheForwardedOrganizationOnly() {
        callerIs(null);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "shared", null, ADMIN);
        callerIs("org-a");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "40", "org a", null, ADMIN);
        SecurityContextHolder.clearContext();
        String path = "/api/v1/config/internal/resolve?keys=t.lowInt";

        Reply forwarded = call("GET", path, Map.of("X-Rider-Service-Token", SERVICE_TOKEN, "X-Tenant-Id", "org-a"), null);
        Reply plain = call("GET", path, Map.of("X-Rider-Service-Token", SERVICE_TOKEN), null);
        Reply untrusted = call("GET", path, Map.of("X-Tenant-Id", "org-a"), null);

        assertThat(forwarded.object().at("/values/t.lowInt/value").asText()).isEqualTo("40");
        assertThat(plain.object().at("/values/t.lowInt/value").asText()).isEqualTo("20");
        assertThat(untrusted.status()).isEqualTo(401);
    }

    @Test
    void anAdminTokenCarriesItsOrganizationIntoTheAdminApi() {
        callerIs(null);
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "20", "shared", null, ADMIN);
        callerIs("org-a");
        changes.set("t.lowInt", ScopeType.GLOBAL, null, "40", "org a", null, ADMIN);
        SecurityContextHolder.clearContext();

        Reply ownerA = call("GET", "/api/v1/config/settings/t.lowInt", Map.of("Authorization", "Bearer " + tokenWithTenant("org-a")), null);
        Reply ownerB = call("GET", "/api/v1/config/settings/t.lowInt", Map.of("Authorization", "Bearer " + tokenWithTenant("org-b")), null);
        Reply noOrg = admin("GET", "/api/v1/config/settings/t.lowInt", null);

        assertThat(ownerA.object().at("/globalValue/value").asText()).isEqualTo("40");
        assertThat(ownerB.object().at("/globalValue/value").asText()).isEqualTo("20");
        assertThat(noOrg.object().at("/globalValue/value").asText()).isEqualTo("20");
    }

    // ------------------------------------------------------------------ content

    private static BannerRequest banner(String title) {
        return new BannerRequest(title, "https://img/x.png", null, null, null, null, null, null, 0, true);
    }

    @Test
    void bannersAreStampedHiddenFromOtherOrganizationsAndSharedOnesAreReadOnlyForThem() {
        callerIs(null);
        Long shared = banners.create(banner("shared"), "admin").id();
        callerIs("org-a");
        Long own = banners.create(banner("own a"), "admin").id();
        callerIs("org-b");
        Long other = banners.create(banner("own b"), "admin").id();

        callerIs("org-a");
        assertThat(banners.list(null, null, null, null, null, 0, 20).content()).extracting("title").containsExactlyInAnyOrder("shared", "own a");
        assertThat(banners.visible(null, null, null)).extracting("title").containsExactlyInAnyOrder("shared", "own a");
        assertThat(banners.get(shared).title()).isEqualTo("shared");
        assertThatThrownBy(() -> banners.get(other)).isInstanceOf(ConfigException.class);
        assertThatThrownBy(() -> banners.update(other, banner("hijack"), "a")).isInstanceOf(ConfigException.class);
        assertThatThrownBy(() -> banners.delete(shared))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThat(banners.update(own, banner("own a v2"), "a").title()).isEqualTo("own a v2");
        assertThat(jdbc.queryForObject("select tenant_id from config_banner where id = ?", String.class, own)).isEqualTo("org-a");

        callerIs(null);
        assertThat(banners.list(null, null, null, null, null, 0, 20).content()).extracting("title").containsExactly("shared");
        assertThatThrownBy(() -> banners.update(own, banner("platform"), "p")).isInstanceOf(ConfigException.class);
        assertThat(banners.update(shared, banner("shared v2"), "p").title()).isEqualTo("shared v2");
    }

    @Test
    void anAnonymousPublicCallerSeesSharedContentOnly() {
        callerIs(null);
        banners.create(banner("shared"), "admin");
        callerIs("org-a");
        banners.create(banner("own a"), "admin");
        SecurityContextHolder.clearContext();

        Reply anonymous = anonymous("GET", "/api/v1/config/public/banners");
        Reply member = call("GET", "/api/v1/config/public/banners", Map.of("Authorization", "Bearer " + tokenWithTenant("org-a")), null);

        assertThat(anonymous.object()).hasSize(1);
        assertThat(anonymous.object().get(0).get("title").asText()).isEqualTo("shared");
        assertThat(member.object()).hasSize(2);
    }

    @Test
    void faqsAreSeparatedPerOrganizationToo() {
        callerIs(null);
        faqs.create(new FaqRequest("shared q", "a", null, null, null, 0, true), "admin");
        callerIs("org-a");
        faqs.create(new FaqRequest("a q", "a", null, null, null, 0, true), "admin");
        callerIs("org-b");

        assertThat(faqs.visible(null, null, null)).extracting("question").containsExactly("shared q");
        callerIs("org-a");
        assertThat(faqs.visible(null, null, null)).extracting("question").containsExactlyInAnyOrder("shared q", "a q");
    }

    @Test
    void theAppVersionPolicyOfAnOrganizationWinsOverTheSharedOne() {
        callerIs(null);
        versions.create(new AppVersionRequest("CUSTOMER", "ANDROID", "1.0.0", "2.0.0", false, null, null, true), "admin");
        callerIs("org-a");
        versions.create(new AppVersionRequest("CUSTOMER", "ANDROID", "3.0.0", "4.0.0", false, null, null, true), "admin");

        callerIs("org-a");
        assertThat(versions.publicVersion("CUSTOMER", "ANDROID", null, null).orElseThrow().minVersion()).isEqualTo("3.0.0");
        callerIs("org-b");
        assertThat(versions.publicVersion("CUSTOMER", "ANDROID", null, null).orElseThrow().minVersion()).isEqualTo("1.0.0");
        callerIs(null);
        assertThat(versions.publicVersion("CUSTOMER", "ANDROID", null, null).orElseThrow().minVersion()).isEqualTo("1.0.0");
    }

    @Test
    void citiesCanBeDefinedPerOrganizationAndAreHiddenFromOthers() {
        callerIs("org-a");
        cities.create(new CreateCityRequest("MYS", "Mysuru", "Asia/Kolkata"), "admin");
        cities.create(new CreateCityRequest("BLR", "Bengaluru (A)", "Asia/Kolkata"), "admin");

        assertThat(cities.list(false)).extracting("code").containsExactly("BLR", "DEL", "MYS");
        assertThat(cities.get("BLR").name()).isEqualTo("Bengaluru (A)");
        assertThatThrownBy(() -> cities.create(new CreateCityRequest("MYS", "again", "Asia/Kolkata"), "admin"))
                .isInstanceOf(ConfigException.class);
        callerIs("org-b");
        assertThat(cities.list(false)).extracting("code").containsExactly("BLR", "DEL");
        assertThat(cities.get("BLR").name()).isEqualTo("Bengaluru");
        assertThatThrownBy(() -> cities.get("MYS")).isInstanceOf(ConfigException.class);
        assertThatThrownBy(() -> cities.deactivate("BLR", "b"))
                .isInstanceOfSatisfying(ConfigException.class, e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }
}
