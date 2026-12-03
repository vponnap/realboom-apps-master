package com.rider.locationservice.geo;

import com.rider.locationservice.config.LocationSettings;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Lightweight noise filter for raw driver GPS pings — an exponential filter
 * (same mathematical family as a Kalman filter, with a fixed rather than
 * optimally-computed gain): smooths jitter and heavily damps implausible
 * jumps (GPS glitches) instead of forwarding the raw signal verbatim to the
 * H3 index or the caller. Does NOT attempt road-snapping (no road-graph data
 * available locally) — out of scope here.
 *
 * Fails open: any error (e.g. Redis unavailable) returns the raw ping
 * unmodified rather than blocking the hot location-update path.
 *
 * <p>Only reads the previous anchor (one Redis command). Writing the new anchor is part of the single
 * per-ping Redis script ({@code DriverPingWriter}), driven by {@link FilteredLocation#storeAsAnchor()}.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class LocationFilterService {

    private final StringRedisTemplate redisTemplate;
    private final LocationFilterProperties properties;
    private final LocationSettings settings;

    public FilteredLocation filter(String driverId, double rawLat, double rawLng,
                                    Double accuracyMeters, long timestampMs) {
        if (!properties.isEnabled()) {
            return new FilteredLocation(rawLat, rawLng);
        }
        try {
            return doFilter(driverId, rawLat, rawLng, accuracyMeters, timestampMs);
        } catch (Exception e) {
            log.warn("Location filter failed for driver {}, passing raw ping through: {}", driverId, e.getMessage());
            return new FilteredLocation(rawLat, rawLng);
        }
    }

    private FilteredLocation doFilter(String driverId, double rawLat, double rawLng,
                                       Double accuracyMeters, long timestampMs) {
        String key = DriverRedisKeys.LOCATION_FILTER_PREFIX + driverId;
        Map<Object, Object> previous = redisTemplate.opsForHash().entries(key);

        if (previous.isEmpty()) {
            return new FilteredLocation(rawLat, rawLng, true);
        }

        double prevLat = Double.parseDouble(previous.get(DriverRedisKeys.FIELD_LAT).toString());
        double prevLng = Double.parseDouble(previous.get(DriverRedisKeys.FIELD_LNG).toString());
        long prevTimestampMs = Long.parseLong(previous.get(DriverRedisKeys.FIELD_TIMESTAMP_MS).toString());

        double elapsedSeconds = (timestampMs - prevTimestampMs) / 1000.0;
        double alpha = alphaFor(accuracyMeters);
        if (elapsedSeconds > 0) {
            double distanceKm = haversineKm(prevLat, prevLng, rawLat, rawLng);
            double impliedSpeedKmh = distanceKm / (elapsedSeconds / 3600.0);
            if (impliedSpeedKmh > settings.maxPlausibleSpeedKmh()) {
                // Likely a GPS glitch — heavily damp it instead of snapping straight to the
                // jump, but don't freeze entirely: a real sustained fast movement still pulls
                // the tracked position along over the next couple of pings.
                alpha *= 0.2;
            }
        }

        double filteredLat = prevLat + alpha * (rawLat - prevLat);
        double filteredLng = prevLng + alpha * (rawLng - prevLng);
        return new FilteredLocation(filteredLat, filteredLng, true);
    }

    // Higher accuracy report (smaller accuracyMeters) => trust the new point more.
    // Unknown accuracy defaults to a middling weight.
    private double alphaFor(Double accuracyMeters) {
        if (accuracyMeters == null || accuracyMeters <= 0) {
            return 0.5;
        }
        double alpha = 20.0 / accuracyMeters;
        return Math.max(0.1, Math.min(0.9, alpha));
    }

    private double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return GeoConstants.EARTH_RADIUS_KM * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
