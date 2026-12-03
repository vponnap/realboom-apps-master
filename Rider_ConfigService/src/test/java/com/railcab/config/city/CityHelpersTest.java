package com.railcab.config.city;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.config.city.model.CityServiceStatus;
import com.railcab.config.city.persistence.ConfigCity;
import com.railcab.configclient.city.GeoMath;

/** The pure city helpers: boundary JSON, geometry mapping and the own-city/LIVE preference. */
class CityHelpersTest {

    private static ConfigCity city(String code, String tenant, CityServiceStatus status, boolean active) {
        ConfigCity c = new ConfigCity();
        c.setCode(code);
        c.setName(code);
        c.setTimezone("UTC");
        c.setTenantId(tenant);
        c.setServiceStatus(status);
        c.setActive(active);
        return c;
    }

    @Test
    void boundaryJsonRoundTripsAndToleratesBadStoredText() {
        List<List<BigDecimal>> points = List.of(List.of(new BigDecimal("17.300000"), new BigDecimal("78.4")),
                List.of(BigDecimal.ONE, BigDecimal.TEN), List.of(BigDecimal.ZERO, BigDecimal.ONE));
        String text = CityBoundaryJson.write(points);
        assertThat(text).isEqualTo("[[17.300000,78.4],[1,10],[0,1]]");
        assertThat(CityBoundaryJson.read(text)).isEqualTo(points);
        assertThat(CityBoundaryJson.write(List.of())).isNull();
        assertThat(CityBoundaryJson.write(null)).isNull();
        assertThat(CityBoundaryJson.read(null)).isEmpty();
        assertThat(CityBoundaryJson.read(" ")).isEmpty();
        assertThat(CityBoundaryJson.read("not json")).isEmpty();
        assertThat(CityBoundaryJson.read("null")).isEmpty();
    }

    @Test
    void geometryUsesTheBoundaryElseTheCircleElseNothing() {
        ConfigCity none = city("A", null, CityServiceStatus.LIVE, true);
        assertThat(CityGeometry.hasArea(none)).isFalse();
        assertThat(CityGeometry.polygon(none)).isEmpty();
        assertThat(CityGeometry.toServiceArea(none).tier()).isNull();

        ConfigCity circle = city("B", "org-a", CityServiceStatus.LIVE, true);
        circle.setCenterLat(new BigDecimal("17.0"));
        circle.setCenterLng(new BigDecimal("78.0"));
        circle.setServiceRadiusKm(new BigDecimal("10"));
        assertThat(CityGeometry.hasArea(circle)).isTrue();
        assertThat(CityGeometry.polygon(circle)).hasSize(CityAreaConstants.CIRCLE_POLYGON_POINTS)
                .allSatisfy(p -> assertThat(GeoMath.haversineKm(17.0, 78.0, p.lat(), p.lng())).isBetween(9.99, 10.01));
        assertThat(CityGeometry.toServiceArea(circle).tenantId()).isEqualTo("org-a");

        circle.setBoundary("[[1,1],[1,2],[2,2]]");
        assertThat(CityGeometry.polygon(circle)).hasSize(3);
        assertThat(CityGeometry.toServiceArea(circle).contains(17.0, 78.0)).isFalse();

        ConfigCity broken = city("C", null, null, true);
        broken.setBoundary("[[1],[1,2],[2,2]]"); // one bad point leaves too few to form an area
        assertThat(CityGeometry.hasArea(broken)).isFalse();
        assertThat(CityGeometry.toServiceArea(broken).serviceStatus()).isNull();
    }

    @Test
    void liveMeansActiveAndLiveAndOwnCitiesComeFirst() {
        ConfigCity sharedLive = city("S", null, CityServiceStatus.LIVE, true);
        ConfigCity ownPaused = city("O", "org-a", CityServiceStatus.PAUSED, true);
        ConfigCity ownLive = city("L", "org-a", CityServiceStatus.LIVE, true);
        assertThat(CityGeometry.isLive(sharedLive)).isTrue();
        assertThat(CityGeometry.isLive(ownPaused)).isFalse();
        assertThat(CityGeometry.isLive(city("I", null, CityServiceStatus.LIVE, false))).isFalse();

        List<ConfigCity> sorted = java.util.stream.Stream.of(sharedLive, ownPaused, ownLive)
                .sorted(CityGeometry.preference("org-a")).toList();
        assertThat(sorted).extracting(ConfigCity::getCode).containsExactly("L", "O", "S");
        assertThat(java.util.stream.Stream.of(ownPaused, sharedLive).sorted(CityGeometry.preference(null)).toList())
                .extracting(ConfigCity::getCode).containsExactly("S", "O");
    }
}
