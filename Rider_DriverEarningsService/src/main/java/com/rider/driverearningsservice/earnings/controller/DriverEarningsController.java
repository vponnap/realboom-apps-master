package com.rider.driverearningsservice.earnings.controller;

import com.rider.driverearningsservice.earnings.dto.DriverEarningsResponse;
import com.rider.driverearningsservice.earnings.dto.DriverPaymentResponse;
import com.rider.driverearningsservice.earnings.dto.DriverPerformanceResponse;
import com.rider.driverearningsservice.earnings.dto.DriverTripTodayResponse;
import com.rider.driverearningsservice.earnings.service.DriverEarningsService;
import com.rider.driverearningsservice.security.OwnershipGuard;
import com.rider.driverearningsservice.shared.constants.ApiPathConstants;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Read-only driver-earnings surface: gross/net earnings by day/week/month, today's completed
 * trips, a capped recent-payments list, and the performance dashboard (rating, trip counts,
 * acceptance rate). Ported from Rider_BookingsAPI's DriverBookingController's
 * earnings/trips-today/payments/performance endpoints, but computed live from
 * Rider_RideService/Rider_CustomerService/Rider_DispatchService rather than a locally-owned
 * ledger — see {@link com.rider.driverearningsservice.earnings.service.EarningsCalculator}'s
 * javadoc for why.
 * <p>
 * Every method forwards the caller's own {@code Authorization} header to
 * {@code RideServiceClient}/{@code CustomerServiceClient} (both require a valid bearer JWT) —
 * see those clients' javadoc for why the caller's own token is reused rather than a minted
 * service identity.
 */
@RestController
@RequestMapping(ApiPathConstants.DRIVER_EARNINGS_API_BASE)
@RequiredArgsConstructor
@Tag(name = "Driver Earnings", description = "Live-computed earnings, today's trips, recent payments, and performance metrics for a driver.")
public class DriverEarningsController {

    private final DriverEarningsService earningsService;

    @Operation(summary = "Get earnings summary",
            description = "Gross/net earnings for today, this week (Monday-start), and this month, plus the platform fee taken this month and the amount currently available for payout (all-time net earnings minus all-time completed payouts). "
                    + "Net and fee come only from each ride's own split (fixed by Rider_RideService from the commission plan); a ride whose split is not fixed yet counts in gross only and is reported in pending_split_daily/weekly/monthly (its gross fare) and pending_split_rides (all-time count), never with an estimated net.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Earnings summary returned"),
            @ApiResponse(responseCode = "403", description = "Caller is not this driver"),
            @ApiResponse(responseCode = "502", description = "Rider_RideService was unreachable or rejected the ride-history lookup")
    })
    @GetMapping("/drivers/{driverId}/earnings")
    public ResponseEntity<DriverEarningsResponse> getEarnings(
            @PathVariable @Parameter(description = "The driver's own id — must match the caller's JWT subject") String driverId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        OwnershipGuard.requireSelf(driverId);
        return ResponseEntity.ok(earningsService.getDriverEarnings(driverId, authorizationHeader));
    }

    @Operation(summary = "Get today's completed trips",
            description = "Every ride for this driver that finished (reached a completed-like RideStatus) since local midnight today.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Today's trips returned (possibly empty)"),
            @ApiResponse(responseCode = "403", description = "Caller is not this driver")
    })
    @GetMapping("/drivers/{driverId}/trips-today")
    public ResponseEntity<List<DriverTripTodayResponse>> getTripsToday(
            @PathVariable @Parameter(description = "The driver's own id — must match the caller's JWT subject") String driverId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        OwnershipGuard.requireSelf(driverId);
        return ResponseEntity.ok(earningsService.getDriverTripsToday(driverId, authorizationHeader));
    }

    @Operation(summary = "Get recent payments",
            description = "Up to the 100 most recent completed rides for this driver, most-recent-first, each shown at its gross charged amount (no fee/net breakdown — see /earnings for that).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Recent payments returned (possibly empty)"),
            @ApiResponse(responseCode = "403", description = "Caller is not this driver")
    })
    @GetMapping("/drivers/{driverId}/payments")
    public ResponseEntity<List<DriverPaymentResponse>> getPayments(
            @PathVariable @Parameter(description = "The driver's own id — must match the caller's JWT subject") String driverId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        OwnershipGuard.requireSelf(driverId);
        return ResponseEntity.ok(earningsService.getDriverPayments(driverId, authorizationHeader));
    }

    @Operation(summary = "Get performance dashboard",
            description = "Real average rating and rating count (from Rider_CustomerService), completed/cancelled trip counts (from Rider_RideService history), and acceptance rate (Rider_DispatchService's own Redis-backed EMA, ×100). missedRides/declinedRides/recentFeedback are intentionally omitted — no service currently exposes those as raw counts/lists (see DriverPerformanceResponse's javadoc); the Flutter client already defaults them to 0/empty.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Performance metrics returned"),
            @ApiResponse(responseCode = "403", description = "Caller is not this driver"),
            @ApiResponse(responseCode = "502", description = "An upstream service (Ride/Customer/Dispatch) was unreachable or rejected the lookup")
    })
    @GetMapping("/drivers/{driverId}/performance")
    public ResponseEntity<DriverPerformanceResponse> getPerformance(
            @PathVariable @Parameter(description = "The driver's own id — must match the caller's JWT subject") String driverId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorizationHeader) {
        OwnershipGuard.requireSelf(driverId);
        return ResponseEntity.ok(earningsService.getDriverPerformance(driverId, authorizationHeader));
    }
}
