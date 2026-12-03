package com.rider.rideservice.location.controller;

import com.rider.rideservice.location.dto.DriverLocationPingRequest;
import com.rider.rideservice.location.dto.DriverLocationUpdate;
import com.rider.rideservice.location.service.DriverLocationRelayService;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.dto.ResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Ride-scoped live driver-location relay REST surface. Mounted under /api/v1 via
 * ApiVersionConfig, same ride-centric path convention as chat/call
 * (`/rides/{rideId}/location`). See DriverLocationRelayService's javadoc for the full design
 * rationale (why this is a second, ride-scoped channel distinct from Location service's own
 * Redis-backed GPS ingestion, and why nothing here touches Postgres).
 *
 * Live delivery is via STOMP on /topic/rides/{rideId}/location (see README "WebSocket contract");
 * this endpoint is the driver app's periodic send action — there is no durable history/fetch
 * endpoint here (unlike chat), since location pings are intentionally not persisted.
 */
@RestController
@RequestMapping("/api/v1/ride/rides/{rideId}/location")
@RequiredArgsConstructor
@Tag(name = "Driver Location", description = "Ride-scoped live driver-location relay — the driver app's periodic ping while a ride is active, fanned out over STOMP to the one rider watching this ride. Not persisted; distinct from Location service's own Redis-backed GPS store.")
public class DriverLocationController {

    private final DriverLocationRelayService driverLocationRelayService;

    @Operation(summary = "Relay a driver location ping",
            description = "Only the ride's assigned driver may call this, and only while the ride is in an assigned/en-route/in-trip status (DRIVER_ASSIGNED through RIDE_STARTED). Broadcasts the update on /topic/rides/{rideId}/location; nothing is written to Postgres.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Location relayed"),
            @ApiResponse(responseCode = "400", description = "Ride is outside the tracking-relevant status window"),
            @ApiResponse(responseCode = "403", description = "Caller is not the ride's assigned driver"),
            @ApiResponse(responseCode = "404", description = "No ride with this id")
    })
    @PostMapping
    public ResponseEntity<ResponseObject> pingLocation(
            @PathVariable @Parameter(description = "Ride id") String rideId,
            @AuthenticationPrincipal AuthPrincipal principal,
            @Valid @RequestBody DriverLocationPingRequest request) {
        DriverLocationUpdate update = driverLocationRelayService.relay(rideId, principal, request);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(update).build());
    }
}
