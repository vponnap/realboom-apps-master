package com.rider.driverearningsservice.incentive.controller;

import com.rider.driverearningsservice.incentive.dto.DriverIncentiveResponse;
import com.rider.driverearningsservice.incentive.service.DriverIncentiveService;
import com.rider.driverearningsservice.security.OwnershipGuard;
import com.rider.driverearningsservice.shared.constants.ApiPathConstants;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * Weekly incentive-rule evaluation and award history — ported from Rider_BookingsAPI's
 * driver/incentive/DriverIncentiveController.java. Two fixes over the monolith (per this
 * session's explicit direction): the eligibility context's averageRating is real (from
 * Rider_CustomerService, not hardcoded 4.0), and tripsWithoutCancellation is a genuine
 * consecutive-trips-since-last-cancellation streak (not the monolith's bug where it was
 * accidentally passed the same value as tripsThisWeek) — see
 * {@link com.rider.driverearningsservice.incentive.rule.DriverIncentiveContext}'s javadoc.
 */
@RestController
@RequestMapping(ApiPathConstants.DRIVER_EARNINGS_API_BASE)
@RequiredArgsConstructor
@Tag(name = "Driver Incentives", description = "Weekly incentive-rule evaluation (rating/trip-count/cancellation-streak bonuses) and award history.")
public class DriverIncentiveController {

    private final DriverIncentiveService incentiveService;

    @Operation(summary = "Evaluate and award this week's incentives",
            description = "Runs every registered IncentiveRule (HIGH_RATING, TRIP_COUNT, ZERO_CANCELLATION) against the driver's current-week context and awards any newly-eligible rule not already awarded this week. Returns only the incentives newly awarded by this call, not the full week's list — see GET .../incentives/weekly for that.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Newly-awarded incentives returned (possibly empty if none newly eligible)"),
            @ApiResponse(responseCode = "403", description = "Caller is not this driver"),
            @ApiResponse(responseCode = "502", description = "An upstream service (Ride/Customer) was unreachable while building the eligibility context")
    })
    @PostMapping("/drivers/{driverId}/incentives/calculate")
    public ResponseEntity<List<DriverIncentiveResponse>> calculateAndAward(
            @PathVariable @Parameter(description = "The driver's own id — must match the caller's JWT subject") String driverId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        OwnershipGuard.requireSelf(driverId);
        return ResponseEntity.ok(incentiveService.calculateAndAwardIncentives(driverId, authorizationHeader));
    }

    @Operation(summary = "Get all-time incentive history", description = "Every incentive ever awarded to this driver, across all weeks.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Incentive history returned (possibly empty)"),
            @ApiResponse(responseCode = "403", description = "Caller is not this driver")
    })
    @GetMapping("/drivers/{driverId}/incentives")
    public ResponseEntity<List<DriverIncentiveResponse>> getIncentives(
            @PathVariable @Parameter(description = "The driver's own id — must match the caller's JWT subject") String driverId) {
        OwnershipGuard.requireSelf(driverId);
        return ResponseEntity.ok(incentiveService.getDriverIncentives(driverId));
    }

    @Operation(summary = "Get one week's incentives", description = "Every incentive awarded to this driver for the week starting on the given Monday.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "That week's incentives returned (possibly empty)"),
            @ApiResponse(responseCode = "403", description = "Caller is not this driver")
    })
    @GetMapping("/drivers/{driverId}/incentives/weekly")
    public ResponseEntity<List<DriverIncentiveResponse>> getWeeklyIncentives(
            @PathVariable @Parameter(description = "The driver's own id — must match the caller's JWT subject") String driverId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @Parameter(description = "The Monday the target week starts on, ISO date (yyyy-MM-dd)") LocalDate weekStart) {
        OwnershipGuard.requireSelf(driverId);
        return ResponseEntity.ok(incentiveService.getWeeklyIncentives(driverId, weekStart));
    }
}
