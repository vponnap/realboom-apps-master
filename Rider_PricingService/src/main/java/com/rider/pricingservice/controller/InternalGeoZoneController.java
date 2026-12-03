package com.rider.pricingservice.controller;

import com.rider.pricingservice.dto.ResponseObject;
import com.rider.pricingservice.dto.ZoneSurgeOverrideRequest;
import com.rider.pricingservice.service.GeoZoneService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Service-to-service geo-zone API: the zone list Rider_DispatchService reads for the airport queue, and the manual
 * zone surge Rider_AdminAPI sets for the admin console. Authenticated by the shared service token
 * ({@code X-Rider-Service-Token}, see ServiceTokenAuthFilter); the organization comes from {@code X-Tenant-Id}
 * (trusted only on a verified service-token call), so a caller reaches its organization's zones plus the shared ones,
 * and changes only its own. Responses use the {@code {status, object, errorMsg}} envelope of InternalPricingController.
 */
@RestController
@RequestMapping("/api/v1/internal/pricing/geo-zones")
@RequiredArgsConstructor
@Tag(name = "Internal geo zones", description = "Zone list and manual zone surge for other services (service token)")
public class InternalGeoZoneController {

    private final GeoZoneService geoZoneService;

    @GetMapping
    @Operation(summary = "Active zones of the organization (own and shared), optionally of one city, all fields")
    public ResponseEntity<ResponseObject> activeZones(@RequestParam(required = false) String cityCode) {
        return ok(geoZoneService.listActive(cityCode));
    }

    @GetMapping("/surge-overrides")
    @Operation(summary = "Zones with a manual surge that has not expired")
    public ResponseEntity<ResponseObject> surgeOverrides() {
        return ok(geoZoneService.listSurgeOverrides());
    }

    @PutMapping("/{id}/surge-override")
    @Operation(summary = "Set or replace a zone's manual surge {multiplier 1..10, expiresAt, setBy}")
    public ResponseEntity<ResponseObject> setSurgeOverride(@PathVariable String id,
                                                           @RequestBody ZoneSurgeOverrideRequest request) {
        return ok(geoZoneService.setSurgeOverride(id, request));
    }

    @DeleteMapping("/{id}/surge-override")
    @Operation(summary = "Remove a zone's manual surge")
    public ResponseEntity<ResponseObject> clearSurgeOverride(@PathVariable String id) {
        return ok(geoZoneService.clearSurgeOverride(id));
    }

    private static ResponseEntity<ResponseObject> ok(Object body) {
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(body).build());
    }
}
