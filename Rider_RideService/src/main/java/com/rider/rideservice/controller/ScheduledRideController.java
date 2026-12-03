package com.rider.rideservice.controller;

import com.rider.rideservice.dto.RescheduleRideRequest;
import com.rider.rideservice.dto.RideResponse;
import com.rider.rideservice.dto.ScheduleRideRequest;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.service.ScheduledRideService;
import com.rider.rideservice.shared.dto.ResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Advance-scheduled ride REST surface — a SCHEDULED ride sits outside RideStateMachine's normal
 * flow until {@link ScheduledRideService#activateDueScheduledRides()} flips it into CREATED at
 * its {@code scheduledAt} time, after which it proceeds through the same lifecycle as any
 * on-demand ride created via {@code POST /rides}.
 */
@RestController
@RequestMapping("/api/v1/ride/rides/scheduled")
@RequiredArgsConstructor
@Tag(name = "Scheduled Rides", description = "Book a ride in advance for a future scheduledAt time; a background scheduler activates it into the normal ride lifecycle when due.")
public class ScheduledRideController {

    private final ScheduledRideService scheduledRideService;

    @Operation(summary = "Schedule a future ride",
            description = "scheduledAt (UTC) must be strictly in the future. Creates the ride in SCHEDULED status; it stays there until the activation scheduler moves it to CREATED.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Ride scheduled"),
            @ApiResponse(responseCode = "400", description = "scheduledAt is not in the future, or the request body is otherwise invalid"),
            @ApiResponse(responseCode = "422", description = "Not bookable here: errorCode RIDE_NOT_SERVICEABLE or RIDE_DROP_OUTSIDE_AREA (only when ride.serviceability.enforce is on); RIDE_AREA_NOT_SERVED when no franchise of a FRANCHISE organization covers the pickup city (always)"),
            @ApiResponse(responseCode = "503", description = "The ride's operator could not be decided (UAM, Config or Rider_FranchiseService unavailable); nothing is booked")
    })
    @PostMapping
    public ResponseEntity<ResponseObject> schedule(@Valid @RequestBody ScheduleRideRequest request) {
        var ride = scheduledRideService.scheduleRide(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }

    @Operation(summary = "List a customer's scheduled rides",
            description = "Paginated list of every ride (any status) ever scheduled by this customer, not filtered to SCHEDULED-only.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page of scheduled rides returned (possibly empty)")
    })
    @GetMapping
    public ResponseEntity<ResponseObject> list(@RequestParam @Parameter(description = "Customer id") String customerId,
                                                @RequestParam(defaultValue = "0") @Parameter(description = "Zero-based page index") int page,
                                                @RequestParam(defaultValue = "20") @Parameter(description = "Page size") int size) {
        Page<RideResponse> result = scheduledRideService
                .listScheduled(customerId, PageRequest.of(page, size))
                .map(RideResponse::from);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(result).build());
    }

    @Operation(summary = "Cancel a scheduled ride",
            description = "Only allowed while the ride is still in SCHEDULED status (once activated it must be cancelled via the normal POST /rides/{rideId}/cancel). If customerId is supplied it must match the ride's own customerId.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Scheduled ride cancelled"),
            @ApiResponse(responseCode = "400", description = "Ride is not SCHEDULED, or customerId does not own this ride"),
            @ApiResponse(responseCode = "404", description = "No scheduled ride with this id")
    })
    @PostMapping("/{rideId}/cancel")
    public ResponseEntity<ResponseObject> cancel(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                  @RequestParam(required = false) @Parameter(description = "Owning customer id, verified against the ride if supplied") String customerId) {
        var ride = scheduledRideService.cancelScheduled(rideId, customerId);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }

    @Operation(summary = "Reschedule a scheduled ride",
            description = "Owner only, and only while the ride is still SCHEDULED. The new scheduledAt (UTC) must be in the future and within the configured advance window (default 30 days). The pre-pickup reminder is re-armed.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ride rescheduled"),
            @ApiResponse(responseCode = "400", description = "Ride is not SCHEDULED, or the new time is not in the allowed window"),
            @ApiResponse(responseCode = "403", description = "Caller does not own this ride"),
            @ApiResponse(responseCode = "404", description = "No scheduled ride with this id"),
            @ApiResponse(responseCode = "409", description = "The ride was activated or changed concurrently; retry")
    })
    @PostMapping("/{rideId}/reschedule")
    public ResponseEntity<ResponseObject> reschedule(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                      @Valid @RequestBody RescheduleRideRequest request,
                                                      @AuthenticationPrincipal AuthPrincipal principal) {
        String owner = principal != null && principal.isCustomer() ? principal.userId() : request.customerId();
        var ride = scheduledRideService.reschedule(rideId, owner, request.scheduledAt());
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }
}
