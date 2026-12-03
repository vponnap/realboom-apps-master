package com.rider.locationservice.maps.route;

import com.rider.locationservice.maps.MapsConstants;
import com.rider.locationservice.maps.MapsProperties;
import com.rider.locationservice.maps.RouteProperties;
import com.rider.locationservice.maps.dto.RouteResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Redis cache of route distance and duration (never geometry), keyed by the active provider and the pickup and drop
 * coordinates rounded to {@code rider.maps.route.cache.coordinate-decimals} places, kept for
 * {@code rider.maps.route.cache.ttl}. Fails open: a Redis error is logged and the route is fetched as if uncached.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RouteSummaryCache {

    private final StringRedisTemplate redisTemplate;
    private final RouteProperties routeProperties;
    private final MapsProperties mapsProperties;

    /** The cached distance and duration for this pair, if any. */
    public Optional<RouteResponse> find(double pickupLat, double pickupLng, double dropLat, double dropLng) {
        if (!routeProperties.getCache().isEnabled()) {
            return Optional.empty();
        }
        try {
            String value = redisTemplate.opsForValue().get(key(pickupLat, pickupLng, dropLat, dropLng));
            return value == null ? Optional.empty() : parse(value);
        } catch (RuntimeException e) {
            log.warn("Route cache read failed, fetching the route instead: {}", e.getMessage());
            return Optional.empty();
        }
    }

    /** Caches a provider's answer. Straight-line estimates are not cached, so a provider outage is not prolonged. */
    public void put(double pickupLat, double pickupLng, double dropLat, double dropLng, RouteResponse route) {
        if (!routeProperties.getCache().isEnabled() || route == null || route.isEstimated()
                || route.getDistanceKm() == null || route.getDurationMinutes() == null) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(key(pickupLat, pickupLng, dropLat, dropLng),
                    route.getDistanceKm() + MapsConstants.ROUTE_CACHE_VALUE_SEPARATOR + route.getDurationMinutes(),
                    routeProperties.getCache().getTtl());
        } catch (RuntimeException e) {
            log.warn("Route cache write failed: {}", e.getMessage());
        }
    }

    String key(double pickupLat, double pickupLng, double dropLat, double dropLng) {
        String provider = mapsProperties.getRouteProvider() == null
                ? ""
                : mapsProperties.getRouteProvider().trim().toLowerCase(Locale.ROOT);
        return MapsConstants.ROUTE_CACHE_KEY_PREFIX + provider + ":"
                + rounded(pickupLat) + "," + rounded(pickupLng) + ";" + rounded(dropLat) + "," + rounded(dropLng);
    }

    private String rounded(double coordinate) {
        return BigDecimal.valueOf(coordinate)
                .setScale(routeProperties.getCache().getCoordinateDecimals(), RoundingMode.HALF_UP)
                .toPlainString();
    }

    private static Optional<RouteResponse> parse(String value) {
        String[] parts = value.split(MapsConstants.ROUTE_CACHE_VALUE_SEPARATOR);
        if (parts.length != 2) {
            return Optional.empty();
        }
        try {
            return Optional.of(RouteResponse.builder()
                    .distanceKm(Double.parseDouble(parts[0]))
                    .durationMinutes(Double.parseDouble(parts[1]))
                    .geometry(List.of())
                    .build());
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
