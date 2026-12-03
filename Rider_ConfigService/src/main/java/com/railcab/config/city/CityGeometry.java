package com.railcab.config.city;

import java.util.Comparator;
import java.util.List;

import com.railcab.config.city.model.CityServiceStatus;
import com.railcab.config.city.persistence.ConfigCity;
import com.railcab.configclient.city.GeoMath;
import com.railcab.configclient.city.GeoPoint;
import com.railcab.configclient.city.ServiceArea;

/**
 * Turns a stored city into the shared geometry types of {@code realboom-config-client}, so this service answers
 * "which city is this point in" exactly as the other services' {@code CityLocator} does.
 */
public final class CityGeometry {

    private CityGeometry() {
    }

    /** True when the city has a usable area: a boundary of at least 3 points, or a centre and a radius. */
    public static boolean hasArea(ConfigCity c) {
        ServiceArea a = toServiceArea(c);
        return a.hasBoundary() || a.hasCircle();
    }

    /** True when the city is active and LIVE. */
    public static boolean isLive(ConfigCity c) {
        return c.isActive() && c.getServiceStatus() == CityServiceStatus.LIVE;
    }

    /** The city as a shared {@link ServiceArea}. */
    public static ServiceArea toServiceArea(ConfigCity c) {
        GeoPoint center = c.getCenterLat() == null || c.getCenterLng() == null ? null
                : new GeoPoint(c.getCenterLat().doubleValue(), c.getCenterLng().doubleValue());
        Double radius = c.getServiceRadiusKm() == null ? null : c.getServiceRadiusKm().doubleValue();
        List<GeoPoint> boundary = CityBoundaryJson.read(c.getBoundary()).stream()
                .filter(p -> p != null && p.size() == 2 && p.get(0) != null && p.get(1) != null)
                .map(p -> new GeoPoint(p.get(0).doubleValue(), p.get(1).doubleValue()))
                .toList();
        return new ServiceArea(c.getCode(), c.getName(), c.getTier() == null ? null : c.getTier().name(),
                c.getTimezone(), c.getServiceStatus() == null ? null : c.getServiceStatus().name(), center, radius,
                boundary, c.getTenantId());
    }

    /** The area as a polygon: the boundary, else the centre + radius circle as a 32-point polygon, else empty. */
    public static List<GeoPoint> polygon(ConfigCity c) {
        ServiceArea a = toServiceArea(c);
        if (a.hasBoundary()) {
            return a.boundary();
        }
        if (a.hasCircle()) {
            return GeoMath.circleAsPolygon(a.center(), a.serviceRadiusKm(), CityAreaConstants.CIRCLE_POLYGON_POINTS);
        }
        return List.of();
    }

    /** Ordering when several cities contain a point: the organization's own city first, then a LIVE one. */
    public static Comparator<ConfigCity> preference(String tenantId) {
        return Comparator.<ConfigCity>comparingInt(c -> tenantId != null && tenantId.equals(c.getTenantId()) ? 0 : 1)
                .thenComparingInt(c -> isLive(c) ? 0 : 1);
    }
}
