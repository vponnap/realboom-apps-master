package com.rider.rideservice.controller;

import java.math.BigDecimal;
import com.rider.rideservice.client.dto.DriverSummary;
import com.rider.rideservice.dto.ActiveRideResponse;
import com.rider.rideservice.dto.AssignDriverRequest;
import com.rider.rideservice.dto.CancelRideRequest;
import com.rider.rideservice.dto.ConfirmCashRequest;
import com.rider.rideservice.dto.ConfirmCollectionRequest;
import com.rider.rideservice.service.DirectCollectionService;
import com.rider.rideservice.dto.CreateRideRequest;
import com.rider.rideservice.dto.PaymentResultRequest;
import com.rider.rideservice.dto.RideResponse;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.CashCollectionChannel;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.service.DriverTripService;
import com.rider.rideservice.service.RideAssignmentService;
import com.rider.rideservice.service.RideCreationService;
import com.rider.rideservice.service.RideService;
import com.rider.rideservice.shared.dto.ResponseObject;
import com.rider.rideservice.trip.RideParticipants;
import com.rider.rideservice.trip.dto.LocationFixRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/**
 * Ride REST surface — server.servlet.context-path=/api/v1, so these are mounted at
 * /api/v1/ride/rides/**. Honors the inter-service contract exactly:
 *   GET  /rides/{rideId}
 *   POST /rides/{rideId}/assign-driver   (called by Dispatch service)
 *   POST /rides/{rideId}/payment-result  (called by Payment service)
 */
@RestController
@RequestMapping("/api/v1/ride/rides")
@RequiredArgsConstructor
@Tag(name = "Rides", description = "Ride lifecycle — create, read, cancel, and every driver/payment state transition (CREATED through CLOSED, per RideStateMachine).")
public class RideController {

    private final RideService rideService;
    private final RideCreationService rideCreationService;
    private final RideAssignmentService rideAssignmentService;
    private final DriverTripService driverTripService;
    private final DirectCollectionService directCollections;

    @Operation(summary = "Create a ride request",
            description = "Resolves a route and pricing estimate (best-effort — degrades to no distance/no estimate rather than failing) and creates the ride in CREATED status, then immediately kicks off driver search (SEARCHING) via Dispatch service.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Ride created and search started"),
            @ApiResponse(responseCode = "400", description = "Invalid request body (missing required fields, unknown vehicleType)"),
            @ApiResponse(responseCode = "422", description = "Not bookable here: errorCode RIDE_NOT_SERVICEABLE, RIDE_DROP_OUTSIDE_AREA or RIDE_PICKUP_RESTRICTED (only when ride.serviceability.enforce is on); RIDE_AREA_NOT_SERVED when no franchise of a FRANCHISE organization covers the pickup city (always)"),
            @ApiResponse(responseCode = "503", description = "The ride's operator could not be decided (UAM, Config or Rider_FranchiseService unavailable); nothing is booked")
    })
    @PostMapping
    public ResponseEntity<ResponseObject> createRide(@Valid @RequestBody CreateRideRequest request) {
        RideRequestEntity ride = rideCreationService.createRide(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }

    /**
     * Embeds {@code driverSummary} (driver display info from Dispatch) alongside the bare
     * {@code driverId} — see RideResponse/RideService javadoc for the degradation behavior
     * (Dispatch unreachable -> null, request still succeeds).
     */
    @Operation(summary = "Get a ride by id",
            description = "Returns the full ride record, enriched with driverSummary (driver display info from Dispatch) when a driver is assigned. driverSummary is null if Dispatch is unreachable or the driver is unknown — the read itself never fails on that. driverSummary.upiId (the driver's own UPI id, for the customer's \"Pay by UPI\" link and QR) is set only for the ride's own customer while a cash or UPI ride is PAYMENT_PENDING; null otherwise.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ride returned"),
            @ApiResponse(responseCode = "404", description = "No ride with this id")
    })
    @GetMapping("/{rideId}")
    public ResponseEntity<RideResponse> getRide(
            @PathVariable @Parameter(description = "Ride id") String rideId,
            @AuthenticationPrincipal AuthPrincipal principal) {
        RideRequestEntity ride = rideService.getRide(rideId);
        DriverSummary driverSummary = directCollections.forCaller(ride,
                rideService.lookupDriverSummary(ride.getDriverId()), principal);
        return ResponseEntity.ok(RideResponse.from(ride, driverSummary));
    }

    /**
     * Deliberately does NOT enrich {@code driverSummary} per row — doing so would fire one
     * blocking Dispatch call per ride on every page of history (N+1). Clients that need driver
     * display info for a historical ride should fetch it via {@code GET /rides/{rideId}}.
     */
    @Operation(summary = "Get paginated ride history",
            description = "Newest first (createdAt DESC, then id DESC), page size capped at 100. Filters by customerId and/or driverId (at least one is required); a DRIVER caller always lists its own rides (driverId from the token), a CUSTOMER caller its own (customerId from the token). Rows are not enriched with driverSummary — fetch a specific ride via GET /rides/{rideId} for that.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page of ride history returned (possibly empty)"),
            @ApiResponse(responseCode = "400", description = "Neither customerId nor driverId supplied")
    })
    @GetMapping("/history")
    public ResponseEntity<ResponseObject> history(
            @RequestParam(required = false) @Parameter(description = "Filter by customer id") String customerId,
            @RequestParam(required = false) @Parameter(description = "Filter by driver id") String driverId,
            @RequestParam(defaultValue = "0") @Parameter(description = "Zero-based page index (negative values read as 0)") int page,
            @RequestParam(defaultValue = RideHistoryConstants.DEFAULT_PAGE_SIZE) @Parameter(description = "Page size, 1..100 (capped)") int size,
            @AuthenticationPrincipal AuthPrincipal principal) {
        // Customers and drivers only ever see their own rides, newest first (RideHistoryScope).
        RideHistoryScope scope = RideHistoryScope.of(principal, customerId, driverId);
        Pageable pageable = RideHistoryScope.pageable(page, size);
        // The fare's split (platform fee, driver share) is shown to the ride's own driver only, never to a customer.
        Page<RideResponse> result = rideService.history(scope.customerId(), scope.driverId(), pageable)
                .map(ride -> RideParticipants.isAssignedDriver(ride, principal)
                        ? RideResponse.from(ride).withSplit(ride.money(ride.getPlatformFee()), ride.money(ride.getDriverShare()))
                        : RideResponse.from(ride));
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(result).build());
    }

    /**
     * The caller's active ride: the customer app restores its trip screen from it, and Rider_CustomerService's
     * account-deletion guard (service token) checks a named customer. A signed-in user always gets their own id from
     * the token (the parameter is ignored, closing the earlier unauthenticated lookup by any customer id); only the
     * service identity may name {@code customerId}.
     */
    @Operation(summary = "The caller's active ride",
            description = "A user token answers for its own id (customerId is ignored); the service token must pass customerId. \"Active\" means any status other than the terminal ones (CLOSED, CANCELLED, EXPIRED, NO_DRIVER, PAYMENT_FAILED).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "hasActiveRide=false and rideId=null if none found"),
            @ApiResponse(responseCode = "400", description = "Service token without customerId"),
            @ApiResponse(responseCode = "401", description = "No valid token")
    })
    @GetMapping("/active")
    public ResponseEntity<ResponseObject> hasActiveRide(
            @RequestParam(required = false) @Parameter(description = "Customer id to check (service token only)") String customerId,
            @AuthenticationPrincipal AuthPrincipal principal) {
        ActiveRideResponse response = rideService.findActiveRide(
                ActiveRideCustomerResolver.customerId(principal, customerId));
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(response).build());
    }

    @Operation(summary = "Cancel a ride",
            description = "Allowed freely from CREATED/SEARCHING/DRIVER_ASSIGNED/DRIVER_ACCEPTED. From DRIVER_ARRIVING a configurable cancellation fee is applied when the rider cancels. Who cancelled (CUSTOMER/DRIVER/SYSTEM) is recorded in cancelledBy: taken from the caller's token when it is a customer or driver, otherwise from the body. Not allowed once the trip has actually started.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ride cancelled"),
            @ApiResponse(responseCode = "400", description = "Ride is in a status that cannot be cancelled (e.g. trip already started), or cancelledBy is not CUSTOMER/DRIVER/SYSTEM"),
            @ApiResponse(responseCode = "404", description = "No ride with this id")
    })
    @PostMapping("/{rideId}/cancel")
    public ResponseEntity<ResponseObject> cancel(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                  @RequestBody CancelRideRequest request,
                                                  @AuthenticationPrincipal AuthPrincipal principal) {
        RideRequestEntity ride = rideService.cancel(rideId, withAuthenticatedActor(request, principal));
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }

    /**
     * A DRIVER or CUSTOMER token decides who is recorded as the canceller, whatever the body says;
     * other callers (internal services) keep the body's {@code cancelledBy}.
     */
    private static CancelRideRequest withAuthenticatedActor(CancelRideRequest request, AuthPrincipal principal) {
        if (principal != null && principal.isDriver()) {
            return new CancelRideRequest(request.reason(), "DRIVER");
        }
        if (principal != null && principal.isCustomer()) {
            return new CancelRideRequest(request.reason(), "CUSTOMER");
        }
        return request;
    }

    @Operation(summary = "Assign a driver to a ride",
            description = "Called by Dispatch service once a driver is matched (SEARCHING -> DRIVER_ASSIGNED). (Re)generates the rider-facing pickup OTP on every call, so a ride reassigned after a driver cancellation never keeps a code the old driver already saw. With pickupDistanceKm, a long-pickup fee from Pricing is added to estimatedFare once per driver (repeating the call for the same driver adds nothing; a new driver replaces the previous fee).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Driver assigned"),
            @ApiResponse(responseCode = "400", description = "Ride is not in SEARCHING status"),
            @ApiResponse(responseCode = "404", description = "No ride with this id")
    })
    @PostMapping("/{rideId}/assign-driver")
    public ResponseEntity<ResponseObject> assignDriver(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                         @Valid @RequestBody AssignDriverRequest request) {
        RideRequestEntity ride = rideAssignmentService.assign(rideId, request);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }

    @Operation(summary = "Driver accepts the assigned ride",
            description = "DRIVER_ASSIGNED -> DRIVER_ACCEPTED.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ride marked accepted"),
            @ApiResponse(responseCode = "400", description = "Ride is not in DRIVER_ASSIGNED status"),
            @ApiResponse(responseCode = "404", description = "No ride with this id")
    })
    @PostMapping("/{rideId}/accept")
    public ResponseEntity<ResponseObject> driverAccept(@PathVariable @Parameter(description = "Ride id") String rideId) {
        RideRequestEntity ride = rideService.driverAccept(rideId);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }

    @Operation(summary = "Driver is en route to pickup",
            description = "DRIVER_ACCEPTED -> DRIVER_ARRIVING. Only the ride's assigned driver. Optional body: the app's location fix {lat, lng, accuracyMeters, capturedAt, overrideReason, overrideNote}; the position is logged only. Fires a best-effort rider notification.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ride marked as driver arriving"),
            @ApiResponse(responseCode = "403", description = "errorCode RIDE_NOT_ASSIGNED_DRIVER: caller is not the ride's assigned driver"),
            @ApiResponse(responseCode = "404", description = "No ride with this id"),
            @ApiResponse(responseCode = "409", description = "errorCode RIDE_INVALID_STATE: ride is not in DRIVER_ACCEPTED status")
    })
    @PostMapping("/{rideId}/driver-arriving")
    public ResponseEntity<ResponseObject> driverArriving(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                           @Valid @RequestBody(required = false) LocationFixRequest fix,
                                                           @AuthenticationPrincipal AuthPrincipal principal) {
        RideRequestEntity ride = driverTripService.driverArriving(rideId, principal, fix);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }

    /** Driver has arrived at the pickup point (DRIVER_AT_PICKUP). */
    @Operation(summary = "Driver has arrived at pickup",
            description = "DRIVER_ARRIVING -> DRIVER_AT_PICKUP. Only the ride's assigned driver. Optional body: location fix. The driver's distance to the pickup (Location's latest ping, else the fix when fresh) is checked against ride.arrival.radiusMeters of the ride's city; refused only when ride.locationCheck.enforce is on. Fires a rider-facing notification.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Ride marked as driver arrived (arrivalDistanceMeters recorded)"),
            @ApiResponse(responseCode = "403", description = "errorCode RIDE_NOT_ASSIGNED_DRIVER"),
            @ApiResponse(responseCode = "404", description = "No ride with this id"),
            @ApiResponse(responseCode = "409", description = "errorCode RIDE_INVALID_STATE: ride is not in DRIVER_ARRIVING status"),
            @ApiResponse(responseCode = "422", description = "errorCode RIDE_NOT_AT_PICKUP (with distanceMeters, radiusMeters), RIDE_LOCATION_REQUIRED or RIDE_LOCATION_OVERRIDE_NOT_ALLOWED (enforced only)")
    })
    @PostMapping("/{rideId}/driver-arrived")
    public ResponseEntity<ResponseObject> driverArrived(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                          @Valid @RequestBody(required = false) LocationFixRequest fix,
                                                          @AuthenticationPrincipal AuthPrincipal principal) {
        RideRequestEntity ride = driverTripService.driverArrived(rideId, principal, fix);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }

    /**
     * The pickup {@code otp} generated in {@code assignDriver} is mandatory — see
     * {@code RideService.startRide(String, String)} for verification and attempt limiting.
     */
    @Operation(summary = "Start the trip",
            description = "DRIVER_AT_PICKUP -> RIDE_STARTED (a missed arriving/arrived is caught up). Only the ride's assigned driver. otp is required and must match the pickup code generated in assign-driver. After 5 wrong attempts (configurable) starting this ride is locked for a cooldown. Optional body: location fix (logged only).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Trip started"),
            @ApiResponse(responseCode = "400", description = "otp missing or incorrect"),
            @ApiResponse(responseCode = "403", description = "errorCode RIDE_NOT_ASSIGNED_DRIVER"),
            @ApiResponse(responseCode = "404", description = "No ride with this id"),
            @ApiResponse(responseCode = "409", description = "errorCode RIDE_INVALID_STATE: ride is not accepted/arriving/at pickup"),
            @ApiResponse(responseCode = "429", description = "Too many incorrect otp attempts; see the Retry-After header")
    })
    @PostMapping("/{rideId}/start")
    public ResponseEntity<ResponseObject> start(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                 @RequestParam(required = false) @Parameter(description = "Rider-facing pickup code generated at assign-driver time (required; a missing value returns 400)") String otp,
                                                 @Valid @RequestBody(required = false) LocationFixRequest fix,
                                                 @AuthenticationPrincipal AuthPrincipal principal) {
        RideRequestEntity ride = driverTripService.startRide(rideId, otp, principal, fix);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }

    @Operation(summary = "Complete the trip",
            description = "RIDE_STARTED -> RIDE_COMPLETED, then immediately advances to PAYMENT_PENDING and syncs trip_history. Only the ride's assigned driver. The ride's estimatedFare (including any long-pickup fee) is always charged: finalFare is ignored for drivers (fare corrections go through the internal admin API). Optional body: location fix; the distance to the drop is checked against ride.completion.radiusMeters, refused only when ride.locationCheck.enforce is on (the driver then requests an early drop).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Trip completed"),
            @ApiResponse(responseCode = "403", description = "errorCode RIDE_NOT_ASSIGNED_DRIVER"),
            @ApiResponse(responseCode = "404", description = "No ride with this id"),
            @ApiResponse(responseCode = "409", description = "errorCode RIDE_INVALID_STATE (not RIDE_STARTED) or EARLY_DROP_CONFIRMATION_REQUIRED (with distanceMeters, radiusMeters)"),
            @ApiResponse(responseCode = "422", description = "errorCode RIDE_LOCATION_REQUIRED or RIDE_LOCATION_OVERRIDE_NOT_ALLOWED (enforced only)")
    })
    @PostMapping("/{rideId}/complete")
    public ResponseEntity<ResponseObject> complete(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                    @RequestParam(required = false) @Parameter(description = "Ignored for drivers (kept for older apps); the estimated fare is charged") BigDecimal finalFare,
                                                    @Valid @RequestBody(required = false) LocationFixRequest fix,
                                                    @AuthenticationPrincipal AuthPrincipal principal) {
        RideRequestEntity ride = driverTripService.completeRide(rideId, finalFare, principal, fix);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }

    @Operation(summary = "Apply a payment result",
            description = "Called by the Payment service once it has processed (or failed to process) the fare. On success the ride is also immediately closed (PAYMENT_COMPLETED -> CLOSED); on failure it moves to PAYMENT_FAILED for a retry flow.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payment result applied"),
            @ApiResponse(responseCode = "400", description = "Ride is not in PAYMENT_PENDING (or PAYMENT_FAILED for a retry) status"),
            @ApiResponse(responseCode = "404", description = "No ride with this id")
    })
    @PostMapping("/{rideId}/payment-result")
    public ResponseEntity<ResponseObject> paymentResult(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                          @Valid @RequestBody PaymentResultRequest request) {
        RideRequestEntity ride = rideService.applyPaymentResult(rideId, request);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }

    @Operation(summary = "Driver confirms a direct collection (cash or UPI)",
            description = "Called with the assigned driver's bearer token once the fare of a cash or UPI ride has been paid to the driver directly. Body {\"channel\":\"CASH\"|\"UPI\"} (UPI = the rider paid the driver's own UPI id). Records the payment as completed through the same path as a successful online payment (PAYMENT_PENDING -> PAYMENT_COMPLETED -> CLOSED), stores the channel on the ride (it goes to the ledger as the sale's payment.channel and to Rider_PaymentService as a CAPTURED CASH or UPI_DIRECT payment) and fixes the fare split. Idempotent: repeating it for an already-paid ride returns the ride unchanged. Gateway privilege: RIDE_COLLECTION_CREATE.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Collection recorded (or already recorded)"),
            @ApiResponse(responseCode = "400", description = "channel is missing or neither CASH nor UPI"),
            @ApiResponse(responseCode = "403", description = "Caller is not this ride's assigned driver"),
            @ApiResponse(responseCode = "404", description = "No ride with this id"),
            @ApiResponse(responseCode = "409", description = "Not a cash or UPI ride, or the ride is not awaiting payment")
    })
    @PostMapping("/{rideId}/confirm-collection")
    public ResponseEntity<ResponseObject> confirmCollection(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                              @AuthenticationPrincipal AuthPrincipal principal,
                                                              @Valid @RequestBody ConfirmCollectionRequest request) {
        RideRequestEntity ride = directCollections.confirm(rideId, principal, CashCollectionChannel.valueOf(request.channel()));
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }

    @Operation(summary = "Driver confirms cash payment (older apps)",
            description = "Kept for older driver apps; same as confirm-collection. Called with the assigned driver's bearer token once the fare of a cash or UPI ride has been collected. Records the payment as completed through the same path as a successful online payment (PAYMENT_PENDING -> PAYMENT_COMPLETED -> CLOSED). Optional body {\"collectedVia\":\"CASH\"|\"UPI\"} (default CASH; UPI = the rider paid the driver's own UPI id) is stored on the ride and recorded in the payment lifecycle metadata, the PAYMENT_COMPLETED frame and push. Idempotent: repeating it for an already-paid ride returns the ride unchanged. Gateway privilege: RIDE_CASH_CONFIRM.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Cash payment recorded (or already recorded)"),
            @ApiResponse(responseCode = "400", description = "collectedVia is neither CASH nor UPI"),
            @ApiResponse(responseCode = "403", description = "Caller is not this ride's assigned driver"),
            @ApiResponse(responseCode = "404", description = "No ride with this id"),
            @ApiResponse(responseCode = "409", description = "Not a cash ride, or the ride is not awaiting payment")
    })
    @PostMapping("/{rideId}/confirm-cash")
    public ResponseEntity<ResponseObject> confirmCash(@PathVariable @Parameter(description = "Ride id") String rideId,
                                                        @AuthenticationPrincipal AuthPrincipal principal,
                                                        @Valid @RequestBody(required = false) ConfirmCashRequest request) {
        CashCollectionChannel collectedVia = request == null || request.collectedVia() == null
                ? CashCollectionChannel.CASH : CashCollectionChannel.valueOf(request.collectedVia());
        RideRequestEntity ride = directCollections.confirm(rideId, principal, collectedVia);
        return ResponseEntity.ok(ResponseObject.builder().status(true).object(RideResponse.from(ride)).build());
    }
}
