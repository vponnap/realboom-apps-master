package com.rider.locationservice.location.controller;

import com.rider.locationservice.location.dto.DriverPositionResponse;
import com.rider.locationservice.location.dto.RouteRequest;
import com.rider.locationservice.maps.IMapsService;
import com.rider.locationservice.shared.dto.ResponseObject;
import com.rider.locationservice.location.service.DriverLocationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service route lookup for Rider_RideService, which prices a ride when it is created and has no
 * end-user token. Authenticated by the shared service token ({@code X-Rider-Service-Token}, see
 * ServiceTokenAuthFilter), never by a user JWT, and not routed through the gateway.
 */
@RestController
@RequestMapping("/api/v1/internal/location")
@RequiredArgsConstructor
public class InternalLocationController {

    private final IMapsService mapsService;
    private final DriverLocationService driverLocationService;

    /** Nearby drivers for Dispatch, which offers a new ride to them and holds no end-user token. */
    @GetMapping("/drivers/nearby")
    public ResponseEntity<ResponseObject> nearby(@RequestParam double lat, @RequestParam double lng,
                                                  @RequestParam(required = false) Double radiusKm,
                                                  @RequestParam(required = false) String vehicleType,
                                                  @RequestParam(required = false) Integer limit) {
        return ResponseEntity.ok(ResponseObject.builder().status(true)
                .object(driverLocationService.findNearby(lat, lng, radiusKm, null, limit)).build());
    }

    /**
     * The driver's latest position, for Rider_RideService (arrival/completion distance checks, live trip sharing). The
     * organization is the caller's ({@code X-Tenant-Id}, trusted only with the service token): a driver of another
     * organization answers 404, exactly like a driver with no known position.
     */
    @GetMapping("/drivers/{driverId}/position")
    public ResponseEntity<ResponseObject> driverPosition(@PathVariable String driverId) {
        return ResponseEntity.ok(ResponseObject.builder().status(true)
                .object(DriverPositionResponse.from(driverLocationService.getCurrentLocation(driverId))).build());
    }

    /** Distance and duration for pricing a ride (Ride reads nothing else), so no geometry is fetched or returned. */
    @PostMapping("/route")
    public ResponseEntity<ResponseObject> route(@Valid @RequestBody RouteRequest request) {
        return ResponseEntity.ok(ResponseObject.builder()
                .status(true)
                .object(mapsService.routeSummary(request.getPickupLat(), request.getPickupLng(),
                        request.getDropLat(), request.getDropLng()))
                .build());
    }
}
