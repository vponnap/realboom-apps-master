package com.rider.locationservice.location.service;

import com.rider.locationservice.geo.GeoConstants;
import com.rider.locationservice.location.LocationConstants;
import com.rider.locationservice.geo.DriverRedisKeys;
import com.rider.locationservice.geo.FilteredLocation;
import com.rider.locationservice.geo.GeoIndex;
import com.rider.locationservice.config.LocationSettings;
import com.rider.locationservice.geo.LocationFilterService;
import com.rider.locationservice.location.dto.DriverLocationResponse;
import com.rider.locationservice.location.dto.LocationPingRequest;
import com.rider.locationservice.location.dto.LocationPingResponse;
import com.rider.locationservice.location.dto.NearbyDriverResponse;
import com.rider.locationservice.location.heartbeat.DriverHeartbeatRepository;
import com.rider.locationservice.location.repository.DriverLocationRepository;
import com.rider.locationservice.location.repository.DriverPingWrite;
import com.rider.locationservice.location.repository.DriverPingWriter;
import com.rider.locationservice.location.repository.StoredLocation;
import com.rider.locationservice.security.TenantAccess;
import com.rider.locationservice.shared.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Owns the driver-location write/read path: GPS filtering -> H3 index update -> last-known-position
 * hash, and the nearby-driver spatial lookup. Redis is the ONLY store here (per HLD ADR-003) — this
 * data is ephemeral and non-authoritative; there is no durable/audit copy in this service.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DriverLocationService {

    private final GeoIndex geoIndex;
    private final LocationFilterService locationFilterService;
    private final LocationSettings locationSettings;
    private final DriverLocationRepository driverLocationRepository;
    private final DriverPingWriter pingWriter;
    private final StringRedisTemplate redisTemplate;
    private final DriverHeartbeatRepository heartbeatRepository;
    private final Clock clock;

    public LocationPingResponse ping(String driverId, LocationPingRequest request) {
        long timestampMs = request.getTimestamp() != null ? request.getTimestamp() : System.currentTimeMillis();

        FilteredLocation filtered = locationFilterService.filter(driverId, request.getLatitude(),
                request.getLongitude(), request.getAccuracyMeters(), timestampMs);

        // One round trip for the anchor, cell index, position and heartbeat (the anchor read above is the other).
        pingWriter.write(new DriverPingWrite(driverId, filtered.latitude(), filtered.longitude(), timestampMs,
                TenantAccess.stamp(), filtered.storeAsAnchor(), clock.millis()));

        boolean smoothed = !approximatelyEqual(request.getLatitude(), filtered.latitude())
                || !approximatelyEqual(request.getLongitude(), filtered.longitude());

        String reason = smoothed
                ? LocationConstants.REASON_SMOOTHED
                : LocationConstants.REASON_ACCEPTED_RAW;

        return LocationPingResponse.builder()
                .accepted(true)
                .reason(reason)
                .rawLatitude(request.getLatitude())
                .rawLongitude(request.getLongitude())
                .storedLatitude(filtered.latitude())
                .storedLongitude(filtered.longitude())
                .timestampMs(timestampMs)
                .build();
    }

    public DriverLocationResponse getCurrentLocation(String driverId) {
        StoredLocation location = driverLocationRepository.findByDriverId(driverId)
                .filter(stored -> TenantAccess.canSee(stored.tenantId()))
                .orElseThrow(() -> new NotFoundException("No known location for driver " + driverId));
        return DriverLocationResponse.builder()
                .driverId(driverId)
                .latitude(location.latitude())
                .longitude(location.longitude())
                .timestampMs(location.timestampMs())
                .build();
    }

    public void removeDriver(String driverId) {
        Optional<StoredLocation> existing = driverLocationRepository.findByDriverId(driverId);
        if (existing.isPresent() && !TenantAccess.canSee(existing.get().tenantId())) {
            // Another organization's driver: act as if it were not there.
            return;
        }
        geoIndex.removeDriver(driverId);
        driverLocationRepository.delete(driverId);
        heartbeatRepository.remove(driverId);
        redisTemplate.delete(DriverRedisKeys.LOCATION_FILTER_PREFIX + driverId);
    }

    /**
     * Nearby-driver spatial search. This service only knows positions — not driver online/
     * availability status or vehicle type (that lives in the Driver/Dispatch service). When
     * {@code candidateDriverIds} is supplied, results are restricted to that set (the caller
     * having already filtered by availability/vehicle type); otherwise every driver found in
     * the index within radius is returned and the caller is responsible for filtering. See
     * README "Nearby-drivers API boundary".
     */
    public List<NearbyDriverResponse> findNearby(double lat, double lng, Double radiusKmParam,
                                                  Set<String> candidateDriverIds, Integer limit) {
        double radiusKm = radiusKmParam != null ? radiusKmParam : locationSettings.surgeRadiusKm();

        List<String> driverIds = geoIndex.findNearbyDriverIds(lat, lng, radiusKm);
        if (candidateDriverIds != null && !candidateDriverIds.isEmpty()) {
            driverIds = driverIds.stream().filter(candidateDriverIds::contains).toList();
        }

        // One pipelined read for every driver's position instead of one round trip per driver.
        Map<String, StoredLocation> locations = driverLocationRepository.findByDriverIds(driverIds);
        List<NearbyDriverResponse> results = new ArrayList<>();
        for (String driverId : driverIds) {
            StoredLocation location = locations.get(driverId);
            if (location == null || !TenantAccess.canSee(location.tenantId())) {
                // Present in the H3 index (indexed) but its last-known hash already expired/missing —
                // skip rather than report a driver with no known position.
                continue;
            }
            double driverLat = location.latitude();
            double driverLng = location.longitude();
            double distanceKm = haversineKm(lat, lng, driverLat, driverLng);
            // H3's gridDisk is a hexagonal superset of the circle — trim anything the k-ring
            // over-included so radiusKm is honored precisely, not just approximately.
            if (distanceKm <= radiusKm) {
                results.add(NearbyDriverResponse.builder()
                        .driverId(driverId)
                        .latitude(driverLat)
                        .longitude(driverLng)
                        .distanceKm(round(distanceKm))
                        .build());
            }
        }

        results.sort(Comparator.comparingDouble(NearbyDriverResponse::getDistanceKm));
        if (limit != null && limit > 0 && results.size() > limit) {
            return results.subList(0, limit);
        }
        return results;
    }

    private boolean approximatelyEqual(double a, double b) {
        return Math.abs(a - b) < 1e-9;
    }

    private double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return GeoConstants.EARTH_RADIUS_KM * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
