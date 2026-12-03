package com.railcab.config.city;

import static com.railcab.config.city.CityServiceAreaTest.HYD_SQUARE;
import static com.railcab.config.city.CityServiceAreaTest.callerIs;
import static com.railcab.config.city.CityServiceAreaTest.circleCity;
import static com.railcab.config.city.CityServiceAreaTest.polygonCity;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.config.definition.model.Risk;
import com.railcab.config.definition.model.ValueType;
import com.railcab.config.definition.persistence.ConfigDefinition;
import com.railcab.config.definition.repository.ConfigDefinitionRepository;
import com.railcab.config.setting.SettingChangeService;
import com.railcab.config.setting.model.ScopeType;
import com.railcab.configtest.support.ConfigIntegrationTest;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * HTTP tests of the two new endpoints on the running application: {@code GET /internal/cities/service-areas}
 * (service credential, organization from X-Tenant-Id) and {@code GET /serviceability} (user token), plus the
 * radius-setting validation when a value is set through the admin API.
 */
class ServiceAreaApiTest extends ConfigIntegrationTest {

    private static final String BASE = "/api/v1/config";
    private static final String AREAS = BASE + "/internal/cities/service-areas";

    @Autowired
    private ConfigDefinitionRepository definitions;
    @Autowired
    private SettingChangeService changes;

    @BeforeEach
    void citiesAndSettings() {
        // the test catalog has none of the city settings: define two of them (LOW risk so a change applies at once)
        definitions.save(definition("dispatch.searchRadiiKm", ValueType.JSON, "[5,10,20]", null));
        definitions.save(definition("ride.dropOutsideArea", ValueType.ENUM, "ALLOW", "ALLOW,ALLOW_WITH_FEE,BLOCK"));
        // (kept between tests, switched off again by the catalog reload of the next test's reset)
        callerIs(null);
        cities.create(circleCity("VJW", "16.5062", "80.6480", "15"), "platform");
        cities.create(polygonCity("PSD", CityServiceAreaTest.square("16.0", "80.0", "16.1", "80.1"), "PAUSED"), "platform");
        callerIs("org-a");
        cities.create(polygonCity("HYD", HYD_SQUARE, null), "admin-a");
        changes.set("dispatch.searchRadiiKm", ScopeType.CITY, "HYD", "[2,4,6]", "metro", null, ADMIN);
        callerIs("org-b");
        cities.create(circleCity("GNT", "16.3067", "80.4365", "12"), "admin-b");
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void clearCaller() {
        SecurityContextHolder.clearContext();
    }

    private ConfigDefinition definition(String key, ValueType type, String def, String enums) {
        ConfigDefinition d = definitions.findByKey(key).orElseGet(ConfigDefinition::new);
        d.setSettingKey(key);
        d.setValueType(type);
        d.setDefaultValue(def);
        d.setEnumValues(enums);
        d.setCategory("Dispatch");
        d.setDescription("test definition of " + key);
        d.setRisk(Risk.LOW);
        d.setCityOverridable(true);
        d.setOwnerService("rider-dispatch");
        d.setActive(true);
        d.setSeedDefault(false);
        return d;
    }

    private static String tokenFor(String tenantId) {
        SecretKey key = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder().subject("admin-1").claim("role", "USER").claim("tenantId", tenantId)
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();
    }

    private Reply user(String tenantId, String path) {
        return call("GET", path, Map.of("Authorization", "Bearer " + tokenFor(tenantId)), null);
    }

    private Reply service(String tenantId) {
        return call("GET", AREAS, tenantId == null ? Map.of("X-Rider-Service-Token", SERVICE_TOKEN)
                : Map.of("X-Rider-Service-Token", SERVICE_TOKEN, "X-Tenant-Id", tenantId), null);
    }

    private static List<String> codes(JsonNode list) {
        return java.util.stream.StreamSupport.stream(list.spliterator(), false).map(n -> n.get("code").asText()).toList();
    }

    // ------------------------------------------------------------------ internal service areas

    @Test
    void serviceAreasNeedTheServiceCredential() {
        assertThat(anonymous("GET", AREAS).status()).isEqualTo(401);
        assertThat(call("GET", AREAS, Map.of("Authorization", "Bearer " + tokenFor("org-a")), null).status()).isEqualTo(401);
        assertThat(call("GET", AREAS, Map.of("X-Rider-Service-Token", "wrong"), null).status()).isEqualTo(401);
    }

    @Test
    void serviceAreasAreThoseOfTheForwardedOrganizationPlusShared() {
        Reply a = service("org-a");
        assertThat(a.status()).isEqualTo(200);
        assertThat(codes(a.object())).containsExactly("HYD", "PSD", "VJW");
        JsonNode hyd = a.object().get(0);
        assertThat(hyd.get("tenantId").asText()).isEqualTo("org-a");
        assertThat(hyd.get("tier").asText()).isEqualTo("METRO");
        assertThat(hyd.get("serviceStatus").asText()).isEqualTo("LIVE");
        assertThat(hyd.get("timezone").asText()).isEqualTo("Asia/Kolkata");
        assertThat(hyd.get("boundary")).hasSize(4);
        assertThat(hyd.get("boundary").get(0).get(0).decimalValue()).isEqualByComparingTo("17.30");
        assertThat(hyd.get("boundary").get(0).get(1).decimalValue()).isEqualByComparingTo("78.40");
        JsonNode vjw = a.object().get(2);
        assertThat(vjw.get("centerLat").decimalValue()).isEqualByComparingTo("16.5062");
        assertThat(vjw.get("serviceRadiusKm").decimalValue()).isEqualByComparingTo("15");
        assertThat(vjw.get("tenantId").isNull()).isTrue();
        assertThat(a.object().get(1).get("serviceStatus").asText()).isEqualTo("PAUSED");

        assertThat(codes(service("org-b").object())).containsExactly("GNT", "PSD", "VJW");
        assertThat(codes(service(null).object())).containsExactly("PSD", "VJW");
    }

    // ------------------------------------------------------------------ serviceability

    @Test
    void serviceabilityInsideTheOrganizationsCityReturnsTheCityAndItsSettings() {
        Reply r = user("org-a", BASE + "/serviceability?lat=17.35&lng=78.45");
        assertThat(r.status()).isEqualTo(200);
        JsonNode o = r.object();
        assertThat(o.get("serviceable").asBoolean()).isTrue();
        assertThat(o.get("cityCode").asText()).isEqualTo("HYD");
        assertThat(o.get("cityName").asText()).isEqualTo("HYD city");
        assertThat(o.get("tier").asText()).isEqualTo("METRO");
        assertThat(o.get("serviceStatus").asText()).isEqualTo("LIVE");
        assertThat(o.get("timezone").asText()).isEqualTo("Asia/Kolkata");
        assertThat(o.get("settings").get("dispatch.searchRadiiKm").get("value").asText()).isEqualTo("[2,4,6]");
        assertThat(o.get("settings").get("dispatch.searchRadiiKm").get("source").asText()).isEqualTo("CITY");
        assertThat(o.get("settings").get("ride.dropOutsideArea").get("source").asText()).isEqualTo("DEFAULT");
        assertThat(o.get("settings").has("pricing.zones.enabled")).isFalse(); // not in the test catalog
    }

    @Test
    void anotherOrganizationDoesNotSeeTheCityAndGetsGlobalValues() {
        JsonNode o = user("org-b", BASE + "/serviceability?lat=17.35&lng=78.45").object();
        assertThat(o.get("serviceable").asBoolean()).isFalse();
        assertThat(o.get("cityCode").isNull()).isTrue();
        assertThat(o.get("settings").get("dispatch.searchRadiiKm").get("value").asText()).isEqualTo("[5,10,20]");
        assertThat(o.get("settings").get("dispatch.searchRadiiKm").get("source").asText()).isEqualTo("DEFAULT");

        JsonNode own = user("org-b", BASE + "/serviceability?lat=16.31&lng=80.44").object();
        assertThat(own.get("cityCode").asText()).isEqualTo("GNT");
        assertThat(own.get("serviceable").asBoolean()).isTrue();
    }

    @Test
    void pausedCityIsFoundButNotServiceable() {
        JsonNode o = user("org-a", BASE + "/serviceability?lat=16.05&lng=80.05").object();
        assertThat(o.get("cityCode").asText()).isEqualTo("PSD");
        assertThat(o.get("serviceStatus").asText()).isEqualTo("PAUSED");
        assertThat(o.get("serviceable").asBoolean()).isFalse();
    }

    @Test
    void serviceabilityValidatesTheCoordinatesAndNeedsAToken() {
        assertThat(anonymous("GET", BASE + "/serviceability?lat=17&lng=78").status()).isEqualTo(401);
        assertThat(user("org-a", BASE + "/serviceability?lat=17").status()).isEqualTo(400);
        assertThat(user("org-a", BASE + "/serviceability?lat=95&lng=78").status()).isEqualTo(400);
        assertThat(user("org-a", BASE + "/serviceability?lat=17&lng=181").status()).isEqualTo(400);
        assertThat(user("org-a", BASE + "/serviceability?lat=abc&lng=78").status()).isEqualTo(400);
    }

    // ------------------------------------------------------------------ city API carries the new fields

    @Test
    void cityApiAcceptsAndReturnsTheServiceAreaFields() {
        Reply created = admin("POST", BASE + "/cities", "{\"code\":\"tnl\",\"name\":\"Tenali\",\"timezone\":\"Asia/Kolkata\","
                + "\"tier\":\"TOWN\",\"centerLat\":16.2420,\"centerLng\":80.6400,\"serviceRadiusKm\":6,"
                + "\"serviceStatus\":\"COMING_SOON\",\"locationId\":\"loc-7\"}");
        assertThat(created.status()).isEqualTo(201);
        assertThat(created.object().get("tier").asText()).isEqualTo("TOWN");
        assertThat(created.object().get("serviceStatus").asText()).isEqualTo("COMING_SOON");
        assertThat(created.object().get("locationId").asText()).isEqualTo("loc-7");

        Reply bad = admin("POST", BASE + "/cities", "{\"code\":\"bad\",\"name\":\"Bad\",\"timezone\":\"UTC\",\"centerLat\":91,"
                + "\"centerLng\":1}");
        assertThat(bad.status()).isEqualTo(400);
        Reply overlap = admin("PATCH", BASE + "/cities/TNL", "{\"serviceStatus\":\"LIVE\",\"serviceRadiusKm\":60}");
        assertThat(overlap.status()).isEqualTo(409); // a 60 km circle around Tenali reaches the shared VJW
        assertThat(admin("GET", BASE + "/cities/TNL", null).object().get("serviceRadiusKm").decimalValue())
                .isEqualByComparingTo("6");
    }

    @Test
    void radiusSettingValuesAreValidatedWhenSet() {
        String path = BASE + "/settings/dispatch.searchRadiiKm";
        assertThat(admin("PUT", path, "{\"scope\":\"GLOBAL\",\"value\":[2,4,6],\"reason\":\"ok\"}").status()).isEqualTo(200);
        Reply descending = admin("PUT", path, "{\"scope\":\"GLOBAL\",\"value\":[6,4],\"reason\":\"bad\"}");
        assertThat(descending.status()).isEqualTo(400);
        assertThat(descending.body().toString()).contains("ascending");
        assertThat(admin("PUT", path, "{\"scope\":\"GLOBAL\",\"value\":[0.2],\"reason\":\"bad\"}").status()).isEqualTo(400);
        assertThat(admin("PUT", path, "{\"scope\":\"GLOBAL\",\"value\":[1,2,3,4,5,6,7],\"reason\":\"bad\"}").status()).isEqualTo(400);
    }
}
