package com.railcab.config.city;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.railcab.config.city.dto.CityRequests.CityView;
import com.railcab.config.city.dto.CityRequests.CreateCityRequest;
import com.railcab.config.city.dto.CityRequests.ServiceAreaView;
import com.railcab.config.city.dto.CityRequests.UpdateCityRequest;
import com.railcab.config.common.ConfigException;
import com.railcab.config.security.AuthPrincipal;
import com.railcab.configtest.support.ConfigIntegrationTest;

/**
 * City service areas (section 7.1): new fields stored and returned, validation of every field, no overlap of LIVE
 * cities of the same owner, and organization separation of the service-area list.
 */
class CityServiceAreaTest extends ConfigIntegrationTest {

    /** About 10 km x 10 km around central Hyderabad. */
    static final List<List<BigDecimal>> HYD_SQUARE = square("17.30", "78.40", "17.39", "78.49");
    /** Overlaps the east half of {@link #HYD_SQUARE}. */
    static final List<List<BigDecimal>> HYD_EAST = square("17.32", "78.45", "17.42", "78.60");
    /** Shares only the east border of {@link #HYD_SQUARE}. */
    static final List<List<BigDecimal>> HYD_NEIGHBOUR = square("17.30", "78.49", "17.39", "78.58");

    static List<List<BigDecimal>> square(String lat1, String lng1, String lat2, String lng2) {
        return List.of(List.of(new BigDecimal(lat1), new BigDecimal(lng1)), List.of(new BigDecimal(lat1), new BigDecimal(lng2)),
                List.of(new BigDecimal(lat2), new BigDecimal(lng2)), List.of(new BigDecimal(lat2), new BigDecimal(lng1)));
    }

    static CreateCityRequest polygonCity(String code, List<List<BigDecimal>> boundary, String status) {
        return new CreateCityRequest(code, code + " city", "Asia/Kolkata", "METRO", null, null, null, boundary, status, null);
    }

    static CreateCityRequest circleCity(String code, String lat, String lng, String radiusKm) {
        return new CreateCityRequest(code, code + " city", "Asia/Kolkata", "TOWN", new BigDecimal(lat), new BigDecimal(lng),
                new BigDecimal(radiusKm), null, null, null);
    }

    static UpdateCityRequest updateArea(List<List<BigDecimal>> boundary, String status) {
        return new UpdateCityRequest(null, null, null, null, null, null, null, boundary, status, null);
    }

    static void callerIs(String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("admin-1", tenantId, false), null, List.of()));
    }

    static void serviceIs(String tenantId) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal("internal-service", tenantId, true), null, List.of()));
    }

    @AfterEach
    void clearCaller() {
        SecurityContextHolder.clearContext();
    }

    private static void assertBadRequest(Runnable call, String message) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(ConfigException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getMessage()).contains(message);
        });
    }

    // ------------------------------------------------------------------ fields

    @Test
    void newFieldsAreStoredNormalisedAndReturned() {
        callerIs("org-a");
        CityView v = cities.create(new CreateCityRequest("gnt", "Guntur", "Asia/Kolkata", "tier_2",
                new BigDecimal("16.3067"), new BigDecimal("80.4365"), new BigDecimal("12.5"), null, "coming_soon",
                " loc-42 "), "admin-1");

        assertThat(v.code()).isEqualTo("GNT");
        assertThat(v.tier()).isEqualTo("TIER_2");
        assertThat(v.serviceStatus()).isEqualTo("COMING_SOON");
        assertThat(v.centerLat()).isEqualByComparingTo("16.3067");
        assertThat(v.centerLng()).isEqualByComparingTo("80.4365");
        assertThat(v.serviceRadiusKm()).isEqualByComparingTo("12.5");
        assertThat(v.boundary()).isEmpty();
        assertThat(v.locationId()).isEqualTo("loc-42");
        assertThat(cities.get("gnt")).isEqualTo(cities.list(false).stream().filter(c -> c.code().equals("GNT")).findFirst().orElseThrow());
        assertThat(jdbc.queryForObject("select service_status from config_city where code = 'GNT'", String.class))
                .isEqualTo("COMING_SOON");
    }

    @Test
    void existingCitiesDefaultToLiveWithoutAnArea() {
        CityView blr = cities.get("BLR");
        assertThat(blr.serviceStatus()).isEqualTo("LIVE");
        assertThat(blr.tier()).isNull();
        assertThat(blr.centerLat()).isNull();
        assertThat(blr.boundary()).isEmpty();
        assertThat(cities.serviceAreas()).isEmpty(); // a city without an area is not a service area
    }

    @Test
    void updateChangesOnlyTheGivenFieldsAndEmptyValuesClear() {
        callerIs("org-a");
        cities.create(new CreateCityRequest("HYD", "Hyderabad", "Asia/Kolkata", "METRO", new BigDecimal("17.385"),
                new BigDecimal("78.4867"), new BigDecimal("8"), HYD_SQUARE, null, "loc-1"), "admin-1");

        CityView renamed = cities.update("HYD", new UpdateCityRequest("Hyderabad Metro", null, null), "admin-1");
        assertThat(renamed.boundary()).hasSize(4);
        assertThat(renamed.tier()).isEqualTo("METRO");

        CityView cleared = cities.update("HYD", new UpdateCityRequest(null, null, null, "", null, null,
                new BigDecimal("9.25"), List.of(), "PAUSED", ""), "admin-1");
        assertThat(cleared.tier()).isNull();
        assertThat(cleared.boundary()).isEmpty();
        assertThat(cleared.locationId()).isNull();
        assertThat(cleared.serviceStatus()).isEqualTo("PAUSED");
        assertThat(cleared.serviceRadiusKm()).isEqualByComparingTo("9.25");
        assertThat(cleared.centerLat()).isEqualByComparingTo("17.385");

        CityView moved = cities.update("HYD", new UpdateCityRequest(null, null, null, null, new BigDecimal("17.4"),
                new BigDecimal("78.5"), null, null, null, null), "admin-1");
        assertThat(moved.centerLat()).isEqualByComparingTo("17.4");
        assertThat(moved.name()).isEqualTo("Hyderabad Metro");
    }

    // ------------------------------------------------------------------ validation

    @Test
    void coordinatesRadiusAndCentrePairAreValidated() {
        assertBadRequest(() -> cities.create(new CreateCityRequest("X1", "X", "UTC", null, new BigDecimal("91"),
                BigDecimal.ONE, null, null, null, null), "a"), "between -90 and 90");
        assertBadRequest(() -> cities.create(new CreateCityRequest("X1", "X", "UTC", null, BigDecimal.ONE,
                new BigDecimal("-180.5"), null, null, null, null), "a"), "between -180 and 180");
        assertBadRequest(() -> cities.create(new CreateCityRequest("X1", "X", "UTC", null, BigDecimal.ONE,
                null, null, null, null, null), "a"), "given together");
        assertBadRequest(() -> cities.create(circleCity("X1", "17", "78", "0.4"), "a"), "between 0.5 and 200");
        assertBadRequest(() -> cities.create(circleCity("X1", "17", "78", "200.01"), "a"), "between 0.5 and 200");
        assertBadRequest(() -> cities.create(new CreateCityRequest("X1", "X", "UTC", null, null, null,
                BigDecimal.TEN, null, null, null), "a"), "needs centerLat and centerLng");
        assertBadRequest(() -> cities.update("BLR", new UpdateCityRequest(null, null, null, null, null,
                BigDecimal.ONE, null, null, null, null), "a"), "given together");
        assertThat(cities.list(false)).extracting(CityView::code).containsExactly("BLR", "DEL");
    }

    @Test
    void boundaryNeedsThreeToFiveHundredValidPoints() {
        List<List<BigDecimal>> two = HYD_SQUARE.subList(0, 2);
        assertBadRequest(() -> cities.create(polygonCity("X1", two, null), "a"), "between 3 and 500 points");
        List<List<BigDecimal>> tooMany = java.util.Collections.nCopies(501, HYD_SQUARE.get(0));
        assertBadRequest(() -> cities.create(polygonCity("X1", tooMany, null), "a"), "between 3 and 500 points");
        List<List<BigDecimal>> shortPoint = List.of(HYD_SQUARE.get(0), List.of(BigDecimal.ONE), HYD_SQUARE.get(2));
        assertBadRequest(() -> cities.create(polygonCity("X1", shortPoint, null), "a"), "point 2 must be [lat, lng]");
        List<List<BigDecimal>> badLat = List.of(HYD_SQUARE.get(0), HYD_SQUARE.get(1), List.of(new BigDecimal("95"), BigDecimal.ONE));
        assertBadRequest(() -> cities.create(polygonCity("X1", badLat, null), "a"), "point 3 latitude");
        java.util.List<BigDecimal> withNull = new java.util.ArrayList<>();
        withNull.add(null);
        withNull.add(BigDecimal.ONE);
        List<List<BigDecimal>> nullPoint = List.of(HYD_SQUARE.get(0), HYD_SQUARE.get(1), withNull);
        assertBadRequest(() -> cities.create(polygonCity("X1", nullPoint, null), "a"), "point 3 must be [lat, lng]");
    }

    @Test
    void tierStatusAndLocationAreValidated() {
        assertBadRequest(() -> cities.create(new CreateCityRequest("X1", "X", "UTC", "MEGA", null, null, null, null,
                null, null), "a"), "tier must be one of");
        assertBadRequest(() -> cities.create(new CreateCityRequest("X1", "X", "UTC", null, null, null, null, null,
                "OPEN", null), "a"), "serviceStatus must be one of");
        assertBadRequest(() -> cities.update("BLR", new UpdateCityRequest(null, null, null, null, null, null, null,
                null, " ", null), "a"), "serviceStatus must be one of");
        assertBadRequest(() -> cities.create(new CreateCityRequest("X1", "X", "UTC", null, null, null, null, null,
                null, "x".repeat(65)), "a"), "at most 64");
    }

    // ------------------------------------------------------------------ overlap

    @Test
    void liveCitiesOfOneOrganizationMustNotOverlap() {
        callerIs("org-a");
        cities.create(polygonCity("HYD", HYD_SQUARE, null), "admin-1");

        assertThatThrownBy(() -> cities.create(polygonCity("SEC", HYD_EAST, "LIVE"), "admin-1"))
                .isInstanceOfSatisfying(ConfigException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getMessage()).contains("SEC").contains("HYD");
                });
        // a circle around the same centre overlaps as well (compared as a 32-point polygon)
        assertThatThrownBy(() -> cities.create(circleCity("CYB", "17.35", "78.45", "2"), "admin-1"))
                .isInstanceOf(ConfigException.class).hasMessageContaining("overlaps");
        assertThat(jdbc.queryForObject("select count(*) from config_city where tenant_id = 'org-a'", Integer.class)).isEqualTo(1);
    }

    @Test
    void neighboursPausedCitiesAndOtherOrganizationsMayOverlap() {
        callerIs("org-a");
        cities.create(polygonCity("HYD", HYD_SQUARE, null), "admin-1");
        cities.create(polygonCity("NBR", HYD_NEIGHBOUR, null), "admin-1");      // shares a border only
        cities.create(polygonCity("SEC", HYD_EAST, "PAUSED"), "admin-1");      // not LIVE
        callerIs("org-b");
        cities.create(polygonCity("HYD", HYD_SQUARE, null), "admin-2");        // another organization
        callerIs(null);
        cities.create(polygonCity("HYDS", HYD_SQUARE, null), "platform");      // the shared set

        assertThat(jdbc.queryForObject("select count(*) from config_city where boundary is not null", Integer.class)).isEqualTo(5);
    }

    @Test
    void goingLiveOrMovingTheAreaIsCheckedToo() {
        callerIs("org-a");
        cities.create(polygonCity("HYD", HYD_SQUARE, null), "admin-1");
        cities.create(polygonCity("SEC", HYD_EAST, "PAUSED"), "admin-1");
        cities.create(polygonCity("FAR", square("16.0", "80.0", "16.1", "80.1"), null), "admin-1");

        assertThatThrownBy(() -> cities.update("SEC", updateArea(null, "LIVE"), "admin-1"))
                .isInstanceOf(ConfigException.class).hasMessageContaining("overlaps the LIVE city HYD");
        assertThatThrownBy(() -> cities.update("FAR", updateArea(HYD_EAST, null), "admin-1"))
                .isInstanceOf(ConfigException.class).hasMessageContaining("overlaps");
        // deactivating HYD frees the area; reactivating it is then refused
        cities.deactivate("HYD", "admin-1");
        cities.update("SEC", updateArea(null, "LIVE"), "admin-1");
        assertThatThrownBy(() -> cities.update("HYD", new UpdateCityRequest(null, null, true), "admin-1"))
                .isInstanceOf(ConfigException.class).hasMessageContaining("overlaps the LIVE city SEC");
        // changing its own area does not compare a city with itself
        assertThat(cities.update("SEC", updateArea(square("17.33", "78.46", "17.41", "78.59"), null), "admin-1")
                .boundary()).hasSize(4);
    }

    // ------------------------------------------------------------------ organizations

    @Test
    void serviceAreasListOwnAndSharedCitiesAndNeverAnotherOrganizations() {
        callerIs(null);
        cities.create(circleCity("VJW", "16.5062", "80.6480", "15"), "platform");
        cities.create(circleCity("HYD", "17.385", "78.4867", "25"), "platform");
        callerIs("org-a");
        cities.create(polygonCity("HYD", HYD_SQUARE, null), "admin-1");   // own HYD replaces the shared one
        cities.create(circleCity("TNL", "16.2420", "80.6400", "6"), "admin-1");
        callerIs("org-b");
        cities.create(circleCity("GNT", "16.3067", "80.4365", "12"), "admin-2");
        cities.create(new CreateCityRequest("OFF", "Off", "UTC", null, new BigDecimal("10"), new BigDecimal("10"),
                new BigDecimal("5"), null, null, null), "admin-2");
        cities.deactivate("OFF", "admin-2");                                // inactive: not served

        serviceIs("org-a");
        List<ServiceAreaView> a = cities.serviceAreas();
        assertThat(a).extracting(ServiceAreaView::code).containsExactly("HYD", "TNL", "VJW");
        assertThat(a.get(0).tenantId()).isEqualTo("org-a");
        assertThat(a.get(0).boundary()).hasSize(4);
        assertThat(a.get(2).tenantId()).isNull();

        serviceIs("org-b");
        assertThat(cities.serviceAreas()).extracting(ServiceAreaView::code).containsExactly("GNT", "HYD", "VJW");
        assertThat(cities.serviceAreas()).filteredOn(v -> v.code().equals("HYD")).singleElement()
                .satisfies(v -> {
                    assertThat(v.tenantId()).isNull();
                    assertThat(v.centerLat()).isEqualByComparingTo("17.385");
                    assertThat(v.serviceRadiusKm()).isEqualByComparingTo("25");
                    assertThat(v.serviceStatus()).isEqualTo("LIVE");
                    assertThat(v.timezone()).isEqualTo("Asia/Kolkata");
                });

        serviceIs(null);   // no organization forwarded: shared cities only
        assertThat(cities.serviceAreas()).extracting(ServiceAreaView::code).containsExactly("HYD", "VJW");
        callerIs("org-b");
        assertThat(cities.list(false)).extracting(CityView::code).doesNotContain("TNL");
    }
}
