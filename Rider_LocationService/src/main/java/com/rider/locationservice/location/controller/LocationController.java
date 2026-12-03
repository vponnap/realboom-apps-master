package com.rider.locationservice.location.controller;

import com.rider.locationservice.location.dto.GeocodeRequest;
import com.rider.locationservice.location.dto.LocationPingRequest;
import com.rider.locationservice.location.dto.ReverseGeocodeRequest;
import com.rider.locationservice.location.dto.RouteRequest;
import com.rider.locationservice.location.live.LiveFleetConstants;
import com.rider.locationservice.location.live.LiveFleetService;
import com.rider.locationservice.location.service.DriverLocationService;
import com.rider.locationservice.location.service.NearbyDisplayRadiusService;
import com.rider.locationservice.maps.IMapsService;
import com.rider.locationservice.shared.dto.ResponseObject;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Location microservice API. Owns: current driver GPS location (Redis GEO/H3 — ephemeral,
 * non-authoritative per HLD ADR-003), nearby-driver spatial search, GPS noise filtering, and a
 * maps/routing/geocoding proxy. Does NOT own driver availability/status, vehicle type, ride
 * matching, pricing, or payment — see README for the nearby-drivers API boundary.
 */
@RestController
@RequestMapping("/api/v1/location")
@RequiredArgsConstructor
public class LocationController {

    private final DriverLocationService driverLocationService;
    private final IMapsService mapsService;
    private final LiveFleetService liveFleetService;
    private final NearbyDisplayRadiusService nearbyDisplayRadiusService;

    // ── Driver location ─────────────────────────────────────────────────

    @PostMapping("/drivers/{driverId}/ping")
    public ResponseEntity<ResponseObject> ping(@PathVariable String driverId,
                                                @Valid @RequestBody LocationPingRequest request) {
        return ResponseEntity.ok(ResponseObject.builder()
                .status(true)
                .object(driverLocationService.ping(driverId, request))
                .build());
    }

    @GetMapping("/drivers/{driverId}")
    public ResponseEntity<ResponseObject> getCurrentLocation(@PathVariable String driverId) {
        return ResponseEntity.ok(ResponseObject.builder()
                .status(true)
                .object(driverLocationService.getCurrentLocation(driverId))
                .build());
    }

    @DeleteMapping("/drivers/{driverId}")
    public ResponseEntity<ResponseObject> removeDriver(@PathVariable String driverId) {
        driverLocationService.removeDriver(driverId);
        return ResponseEntity.ok(ResponseObject.builder()
                .status(true)
                .object(null)
                .build());
    }

    /**
     * Nearby drivers via H3 spatial search only — no availability/vehicle-type filtering (this
     * service doesn't hold that data). Pass {@code candidateDriverIds} (comma-separated) to
     * restrict results to a set the caller (Dispatch/Driver service) has already screened;
     * otherwise every indexed driver within radius is returned. {@code vehicleType} is accepted
     * for forward-compatible logging only today — see README.
     * <p>
     * Without {@code radiusKm} the radius is {@code geo.nearbyDisplayRadiusKm} for the city at the point (live config
     * only; otherwise the existing default). A given {@code radiusKm} is used as before.
     */
    @GetMapping("/drivers/nearby")
    public ResponseEntity<ResponseObject> nearby(
            @RequestParam double lat,
            @RequestParam double lng,
            @RequestParam(required = false) Double radiusKm,
            @RequestParam(required = false) String vehicleType,
            @RequestParam(required = false) String candidateDriverIds,
            @RequestParam(required = false) Integer limit
    ) {
        Set<String> candidates = null;
        if (candidateDriverIds != null && !candidateDriverIds.isBlank()) {
            candidates = Arrays.stream(candidateDriverIds.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .collect(Collectors.toSet());
        }
        return ResponseEntity.ok(ResponseObject.builder()
                .status(true)
                .object(driverLocationService.findNearby(lat, lng,
                        nearbyDisplayRadiusService.radiusKm(lat, lng, radiusKm), candidates, limit))
                .build());
    }

    /**
     * Admin live map: drivers that pinged within {@code activeWithinSeconds}, most recent first.
     * Paginated and capped (see {@link LiveFleetConstants}); out-of-range parameters answer 400.
     */
    @GetMapping("/drivers/live")
    public ResponseEntity<ResponseObject> live(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) Integer activeWithinSeconds
    ) {
        return ResponseEntity.ok(ResponseObject.builder()
                .status(true)
                .object(liveFleetService.findLive(page, size, activeWithinSeconds))
                .build());
    }

    // ── Maps proxy (geocoding / routing) ────────────────────────────────

    @GetMapping("/geocode")
    public ResponseEntity<ResponseObject> geocode(
            @RequestParam String query,
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng
    ) {
        return ResponseEntity.ok(ResponseObject.builder()
                .status(true)
                .object(mapsService.searchPlaces(query, lat, lng))
                .build());
    }

    @PostMapping("/geocode")
    public ResponseEntity<ResponseObject> geocode(@Valid @RequestBody GeocodeRequest request) {
        return ResponseEntity.ok(ResponseObject.builder()
                .status(true)
                .object(mapsService.searchPlaces(request.getQuery(), request.getLatitude(), request.getLongitude()))
                .build());
    }

    @PostMapping("/reverse-geocode")
    public ResponseEntity<ResponseObject> reverseGeocode(@Valid @RequestBody ReverseGeocodeRequest request) {
        return ResponseEntity.ok(ResponseObject.builder()
                .status(true)
                .object(mapsService.reverseGeocode(request.getLatitude(), request.getLongitude()))
                .build());
    }

    @PostMapping("/route")
    public ResponseEntity<ResponseObject> route(@Valid @RequestBody RouteRequest request) {
        return ResponseEntity.ok(ResponseObject.builder()
                .status(true)
                .object(mapsService.route(request.getPickupLat(), request.getPickupLng(),
                        request.getDropLat(), request.getDropLng()))
                .build());
    }
}
