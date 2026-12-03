package com.rider.pricingservice.service;

import com.railcab.configclient.city.GeoMath;
import com.railcab.configclient.city.GeoPoint;
import com.rider.pricingservice.domain.GeoZoneEntity;
import com.rider.pricingservice.domain.PricingConstants;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Pure zone matching for fares: which zones belong to a city, and which zone a point falls in. When zones overlap the
 * highest {@code priority} wins (ties: the lowest id, so the answer is stable).
 */
public final class GeoZoneMatcher {

    /** Highest priority first, then lowest id. */
    private static final Comparator<GeoZoneEntity> PRECEDENCE =
            Comparator.comparingInt(GeoZoneEntity::getPriority).reversed()
                    .thenComparing(GeoZoneEntity::getId, Comparator.nullsLast(Comparator.naturalOrder()));

    private GeoZoneMatcher() {
    }

    /**
     * The zones of {@code cityCode}: those whose city is that code (case-insensitive) plus those with no city. With no
     * city code every zone is kept (the polygon alone decides).
     */
    public static List<GeoZoneEntity> forCity(Collection<GeoZoneEntity> zones, String cityCode) {
        if (zones == null) {
            return List.of();
        }
        return zones.stream()
                .filter(z -> cityCode == null || z.getCity() == null || z.getCity().isBlank()
                        || z.getCity().trim().equalsIgnoreCase(cityCode))
                .toList();
    }

    /** The winning zone containing the point among those that apply to {@code vehicleType}; empty when none. */
    public static Optional<GeoZoneEntity> match(Collection<GeoZoneEntity> zones, Double lat, Double lng,
                                                String vehicleType) {
        if (zones == null || lat == null || lng == null) {
            return Optional.empty();
        }
        GeoPoint point = new GeoPoint(lat, lng);
        return zones.stream()
                .filter(z -> z.appliesTo(vehicleType))
                .filter(z -> contains(z, point))
                .min(PRECEDENCE);
    }

    /** True when the zone's polygon contains the point; a zone with fewer than three valid points contains nothing. */
    public static boolean contains(GeoZoneEntity zone, GeoPoint point) {
        List<double[]> coordinates = zone.getPolygonCoordinates();
        if (coordinates == null || coordinates.size() < PricingConstants.MIN_POLYGON_POINTS) {
            return false;
        }
        List<GeoPoint> polygon = coordinates.stream()
                .filter(c -> c != null && c.length == 2)
                .map(c -> new GeoPoint(c[0], c[1]))
                .toList();
        return polygon.size() >= PricingConstants.MIN_POLYGON_POINTS && GeoMath.pointInPolygon(point, polygon);
    }
}
