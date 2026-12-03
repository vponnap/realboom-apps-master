package com.rider.driverearningsservice.payout.controller;

import com.rider.driverearningsservice.payout.dto.DriverPayoutRequest;
import com.rider.driverearningsservice.payout.dto.DriverPayoutResponse;
import com.rider.driverearningsservice.payout.service.DriverPayoutService;
import com.rider.driverearningsservice.security.OwnershipGuard;
import com.rider.driverearningsservice.shared.constants.ApiPathConstants;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Payout requests — ported from Rider_BookingsAPI's POST /driver/{driverId}/payout-request and
 * GET .../payout-history, same business rules (one pending payout at a time, capped at what's
 * actually available). Unlike the monolith, bank details are supplied fresh on every request
 * rather than looked up from a stored driver profile — see
 * {@link com.rider.driverearningsservice.payout.entity.DriverPayoutEntity}'s javadoc for why.
 */
@RestController
@RequestMapping(ApiPathConstants.DRIVER_EARNINGS_API_BASE)
@RequiredArgsConstructor
@Tag(name = "Driver Payouts", description = "Payout requests against a driver's available earnings, and payout history.")
public class DriverPayoutController {

    private final DriverPayoutService payoutService;

    @Operation(summary = "Request a payout",
            description = "Rejected if the driver already has a PENDING payout, or if requestedAmount exceeds what's currently available (re-derived live from Rider_RideService's ride history, not cached). Bank details are stored as a snapshot on this request, not looked up — no service currently exposes a driver's stored bank details over HTTP.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Payout request created with status PENDING"),
            @ApiResponse(responseCode = "400", description = "A payout is already pending, or the requested amount exceeds what's available"),
            @ApiResponse(responseCode = "403", description = "Caller is not this driver"),
            @ApiResponse(responseCode = "502", description = "Rider_RideService was unreachable while computing the available amount")
    })
    @PostMapping("/drivers/{driverId}/payout-requests")
    public ResponseEntity<DriverPayoutResponse> requestPayout(
            @PathVariable @Parameter(description = "The driver's own id — must match the caller's JWT subject") String driverId,
            @Valid @RequestBody DriverPayoutRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        OwnershipGuard.requireSelf(driverId);
        DriverPayoutResponse response = payoutService.requestPayout(driverId, request, authorizationHeader);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Get payout history",
            description = "Up to the 50 most recent payout requests for this driver, most-recent-first. accountNumber is masked to its last 4 digits.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Payout history returned (possibly empty)"),
            @ApiResponse(responseCode = "403", description = "Caller is not this driver")
    })
    @GetMapping("/drivers/{driverId}/payout-requests")
    public ResponseEntity<List<DriverPayoutResponse>> getPayoutHistory(
            @PathVariable @Parameter(description = "The driver's own id — must match the caller's JWT subject") String driverId) {
        OwnershipGuard.requireSelf(driverId);
        return ResponseEntity.ok(payoutService.getPayoutHistory(driverId));
    }
}
