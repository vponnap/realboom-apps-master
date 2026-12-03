package com.rider.pricingservice.service;

import com.railcab.configclient.ConfigClient;
import com.railcab.configclient.city.GeoPoint;
import com.railcab.configclient.city.ServiceArea;
import com.rider.pricingservice.domain.FareConfigEntity;
import com.rider.pricingservice.domain.GeoZoneEntity;
import com.rider.pricingservice.domain.VehicleRateEmbeddable;
import com.rider.pricingservice.domain.ZoneType;
import com.rider.pricingservice.security.AuthPrincipal;
import com.rider.pricingservice.security.TenantConstants;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.mock;

/** Shared builders for the city / zone pricing tests: settings, cities, zones and rate cards. */
final class CityPricingFixture {

    /** Hyderabad centre; the city is a 20 km circle around it. */
    static final GeoPoint HYD_CENTER = new GeoPoint(17.385, 78.4867);
    /** Inside {@link #pickupSquare()}. */
    static final double PICKUP_LAT = 17.40;
    static final double PICKUP_LNG = 78.48;
    /** Inside {@link #airportSquare()} (about 16 km from the centre: inside the city). */
    static final double AIRPORT_LAT = 17.24;
    static final double AIRPORT_LNG = 78.43;
    /** About 46 km north of the centre: about 26 km outside the city. */
    static final double FAR_LAT = 17.80;
    static final double FAR_LNG = 78.4867;

    private CityPricingFixture() {
    }

    /**
     * A ConfigClient whose getters answer from {@code values} ("key|CITY" first, then "key"), else the fallback passed
     * in, so a test sets only what it needs.
     */
    static ConfigClient configClient(Map<String, Object> values) {
        return mock(ConfigClient.class, invocation -> {
            Object[] args = invocation.getArguments();
            if (args.length == 0 || !(args[0] instanceof String key)) {
                return null;
            }
            String city = args.length >= 3 && args[1] instanceof String c ? c : null;
            if (city != null && values.containsKey(key + "|" + city)) {
                return values.get(key + "|" + city);
            }
            if (values.containsKey(key)) {
                return values.get(key);
            }
            return args[args.length - 1];
        });
    }

    static Map<String, Object> settings() {
        return new HashMap<>();
    }

    static ServiceArea hyderabad(String timezone, String status, String tenantId) {
        return new ServiceArea("HYD", "Hyderabad", "METRO", timezone, status, HYD_CENTER, 20.0, List.of(), tenantId);
    }

    static List<double[]> square(double lat1, double lng1, double lat2, double lng2) {
        List<double[]> points = new ArrayList<>();
        points.add(new double[]{lat1, lng1});
        points.add(new double[]{lat1, lng2});
        points.add(new double[]{lat2, lng2});
        points.add(new double[]{lat2, lng1});
        return points;
    }

    static List<double[]> pickupSquare() {
        return square(17.39, 78.47, 17.41, 78.49);
    }

    static List<double[]> airportSquare() {
        return square(17.23, 78.42, 17.25, 78.44);
    }

    static GeoZoneEntity zone(String id, String city, List<double[]> polygon, ZoneType type, int priority) {
        GeoZoneEntity z = new GeoZoneEntity();
        z.setId(id);
        z.setName("Zone " + id);
        z.setCity(city);
        z.setPolygonCoordinates(polygon);
        z.setZoneType(type);
        z.setPriority(priority);
        z.setCreatedAt(Instant.EPOCH);
        z.setUpdatedAt(Instant.EPOCH);
        return z;
    }

    static FareConfigEntity card(String id, String tenantId, String cityCode, String baseFare, String perKm,
                                 String perMinute, String minimum, double nightPct) {
        VehicleRateEmbeddable rate = new VehicleRateEmbeddable();
        rate.setBaseFare(new BigDecimal(baseFare));
        rate.setPerKmRate(new BigDecimal(perKm));
        rate.setPerMinuteRate(new BigDecimal(perMinute));
        rate.setMinimumFare(new BigDecimal(minimum));
        rate.setNightChargePct(nightPct);
        rate.setWaitingChargePerMin(BigDecimal.ZERO);
        Map<String, VehicleRateEmbeddable> rates = new LinkedHashMap<>();
        rates.put("BIKE", rate);
        rates.put("AUTO", rate);
        FareConfigEntity c = new FareConfigEntity();
        c.setId(id);
        c.setActive(true);
        c.setTenantId(tenantId);
        c.setCityCode(cityCode);
        c.setVehicleRates(rates);
        return c;
    }

    /** Makes the current request a caller of {@code tenantId} with {@code role}. */
    static void callerIs(String role, String tenantId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE, new AuthPrincipal("u1", role, tenantId));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    static void noCaller() {
        RequestContextHolder.resetRequestAttributes();
    }
}
