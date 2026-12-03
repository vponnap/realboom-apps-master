package com.rider.rideservice.controller;

import com.rider.rideservice.dto.SosAlertRequest;
import com.rider.rideservice.dto.SosStatusUpdateRequest;
import com.rider.rideservice.security.AuthPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.rider.rideservice.entity.SosAlertEntity;
import com.rider.rideservice.service.SosService;
import com.rider.rideservice.shared.dto.ResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Emergency SOS alerting REST surface. An unresolved alert is escalated automatically by
 * {@link com.rider.rideservice.service.SosEscalationScheduler} after a configurable threshold —
 * see its javadoc for the escalation channel. Ops and the customer's emergency contact are alerted at creation time by {@link com.rider.rideservice.service.SosService}.
 */
@RestController
@RequestMapping("/api/v1/ride")
@RequiredArgsConstructor
@Tag(name = "SOS", description = "In-ride emergency alerting — raise an SOS during a ride and the support/ops view of all alerts.")
public class SosController {

    private final SosService sosService;

    @Operation(summary = "Raise an SOS alert",
            description = "Persists the alert in NEW status, then immediately notifies the configured ops team and (for customers) the emergency contact stored in the customer profile, via NMS. Notification failures never fail the request. The rideId in the path is authoritative over any rideId in the body.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "SOS alert created")
    })
    @PostMapping("/rides/{rideId}/sos")
    public ResponseEntity<ResponseObject> raise(@PathVariable @Parameter(description = "Ride the alert was raised during") String rideId,
                                                 @Valid @RequestBody SosAlertRequest request) {
        // rideId in path must match body; keep body authoritative but validate consistency.
        var body = request.rideId() != null && request.rideId().equals(rideId)
                ? request
                : new SosAlertRequest(rideId, request.userId(), request.userType(), request.lat(), request.lng(), request.message());
        var response = sosService.createAlert(body);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ResponseObject.builder().status(true).object(response).build());
    }

    /** Support/ops view of all SOS alerts. */
    /** Paged operator list with filters. */
    @Operation(summary = "Search SOS alerts",
            description = "Paged, newest first, optionally filtered by status (NEW, ACKNOWLEDGED, ESCALATED, RESOLVED) and user type (CUSTOMER, DRIVER). Page size is capped at 100.")
    @GetMapping("/sos/search")
    public ResponseEntity<ResponseObject> search(
            @RequestParam(required = false) @Parameter(description = "Status filter") String status,
            @RequestParam(required = false) @Parameter(description = "CUSTOMER or DRIVER") String userType,
            @RequestParam(defaultValue = "0") @Parameter(description = "Zero-based page index") int page,
            @RequestParam(defaultValue = "20") @Parameter(description = "Page size") int size) {
        return ResponseEntity.ok(ResponseObject.builder().status(true)
                .object(sosService.search(status, userType, page, size)).build());
    }

    /** One alert. */
    @Operation(summary = "Get an SOS alert")
    @GetMapping("/sos/{id}")
    public ResponseEntity<ResponseObject> get(@PathVariable String id) {
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(sosService.get(id)).build());
    }

    /** Acknowledge or resolve an alert; the operator is taken from the token. */
    @Operation(summary = "Acknowledge or resolve an SOS alert",
            description = "Moves the alert to ACKNOWLEDGED or RESOLVED and records the operator and an optional note. Resolved alerts cannot be changed.")
    @PatchMapping("/sos/{id}/status")
    public ResponseEntity<ResponseObject> updateStatus(@PathVariable String id,
                                                       @Valid @RequestBody SosStatusUpdateRequest request,
                                                       @AuthenticationPrincipal AuthPrincipal principal) {
        SosAlertEntity updated = sosService.updateStatus(id, request.status(), request.note(), principal.userId());
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(updated).build());
    }

    @Operation(summary = "List all SOS alerts",
            description = "Every SOS alert ever raised, most-recent-first — support/ops dashboard view, not scoped to a single ride or user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Alerts returned (possibly empty)")
    })
    @GetMapping("/sos")
    public ResponseEntity<ResponseObject> listAll() {
        List<SosAlertEntity> alerts = sosService.listAll();
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(alerts).build());
    }
}
