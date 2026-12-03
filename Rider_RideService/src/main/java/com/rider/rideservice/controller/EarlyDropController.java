package com.rider.rideservice.controller;

import com.rider.rideservice.dto.RideResponse;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.service.EarlyDropService;
import com.rider.rideservice.trip.dto.EarlyDropRequest;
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
 * Early drop with customer approval (contract section 7.3). Each call answers the bare {@link RideResponse} (same shape
 * as {@code GET /rides/{rideId}}). Gateway privileges: RIDE_EARLY_DROP_CREATE, RIDE_EARLY_DROP_ACCEPT_CREATE,
 * RIDE_EARLY_DROP_DECLINE_CREATE.
 */
@RestController
@RequestMapping("/api/v1/ride/rides/{rideId}/early-drop")
@RequiredArgsConstructor
@Tag(name = "Early drop", description = "The driver asks to end the trip away from the drop point; the rider accepts (ride completes at the estimated fare) or declines (trip goes on). Unanswered requests are decided after ride.earlyDrop.confirmTimeoutSeconds with ride.earlyDrop.timeoutAction.")
public class EarlyDropController {

    private final EarlyDropService earlyDropService;

    @Operation(summary = "Driver requests an early drop",
            description = "RIDE_STARTED -> EARLY_DROP_REQUESTED. Only the ride's assigned driver. Body (optional): location fix {lat, lng, accuracyMeters, capturedAt, overrideReason, overrideNote} plus reason. Sets earlyDropRequestedAt, earlyDropExpiresAt and actualDropLat/Lng (the requested point), publishes EARLY_DROP_REQUESTED on /topic/rides/{rideId} and pushes it to the rider.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Early drop requested"),
            @ApiResponse(responseCode = "403", description = "errorCode RIDE_NOT_ASSIGNED_DRIVER"),
            @ApiResponse(responseCode = "404", description = "No ride with this id"),
            @ApiResponse(responseCode = "409", description = "errorCode RIDE_INVALID_STATE: ride is not RIDE_STARTED")
    })
    @PostMapping
    public ResponseEntity<RideResponse> request(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                @Valid @RequestBody(required = false) EarlyDropRequest body,
                                                @AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.ok(RideResponse.from(earlyDropService.request(rideId, principal, body)));
    }

    @Operation(summary = "Rider accepts the early drop",
            description = "EARLY_DROP_REQUESTED -> RIDE_COMPLETED -> PAYMENT_PENDING exactly as a normal completion, at the original estimated fare. Only the ride's rider. Publishes EARLY_DROP_ACCEPTED then RIDE_COMPLETED.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ride completed"),
            @ApiResponse(responseCode = "403", description = "errorCode RIDE_NOT_RIDE_CUSTOMER"),
            @ApiResponse(responseCode = "404", description = "No ride with this id"),
            @ApiResponse(responseCode = "409", description = "errorCode RIDE_INVALID_STATE: nothing to answer (already decided)")
    })
    @PostMapping("/accept")
    public ResponseEntity<RideResponse> accept(@PathVariable @Parameter(description = "Ride id") String rideId,
                                               @AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.ok(RideResponse.from(earlyDropService.accept(rideId, principal)));
    }

    @Operation(summary = "Rider declines the early drop",
            description = "EARLY_DROP_REQUESTED -> RIDE_STARTED; the trip goes on. Only the ride's rider. Publishes EARLY_DROP_DECLINED.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Trip continues"),
            @ApiResponse(responseCode = "403", description = "errorCode RIDE_NOT_RIDE_CUSTOMER"),
            @ApiResponse(responseCode = "404", description = "No ride with this id"),
            @ApiResponse(responseCode = "409", description = "errorCode RIDE_INVALID_STATE: nothing to answer (already decided)")
    })
    @PostMapping("/decline")
    public ResponseEntity<RideResponse> decline(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                @AuthenticationPrincipal AuthPrincipal principal) {
        return ResponseEntity.ok(RideResponse.from(earlyDropService.decline(rideId, principal)));
    }
}
