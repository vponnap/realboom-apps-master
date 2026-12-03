package com.rider.admin.surge.controller;

import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.surge.SurgeConstants;
import com.rider.admin.surge.model.SurgeOverrideRequest;
import com.rider.admin.surge.service.SurgeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Manual zone surge for the admin console. {@code zoneId} is the Rider_PricingService geo-zone id; the surge is stored
 * there (and applied to fares while pricing zones are on for the city), the history stays here.
 */
@RestController
@RequestMapping("/api/v1/admin/surge")
@RequiredArgsConstructor
@Tag(name = "Surge", description = "Manual zone surge (stored in Rider_PricingService) and surge history")
public class SurgeController {

    private final SurgeService surgeService;

    @GetMapping("/zones")
    @Operation(summary = "Zones with an active manual surge")
    public ResponseEntity<ResponseObject> getOverrides() {
        return ResponseEntity.ok(ResponseObject.success(surgeService.getOverrides()));
    }

    @PostMapping("/zones/{zoneId}/override")
    @Operation(summary = "Set a zone's manual surge {multiplier 1..10, expiresAt}")
    public ResponseEntity<ResponseObject> setOverride(@PathVariable String zoneId,
                                                       @Valid @RequestBody SurgeOverrideRequest body,
                                                       @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(
                surgeService.setOverride(zoneId, body.multiplier(), body.expiresAt(), auth)));
    }

    @DeleteMapping("/zones/{zoneId}/override")
    @Operation(summary = "Remove a zone's manual surge")
    public ResponseEntity<ResponseObject> removeOverride(@PathVariable String zoneId) {
        surgeService.removeOverride(zoneId);
        return ResponseEntity.ok(ResponseObject.success(null, SurgeConstants.OVERRIDE_REMOVED_MESSAGE));
    }

    @GetMapping("/history")
    @Operation(summary = "Surge history, optionally of one zone")
    public ResponseEntity<ResponseObject> getHistory(@RequestParam(required = false) String zoneId) {
        return ResponseEntity.ok(ResponseObject.success(surgeService.getHistory(zoneId)));
    }
}
