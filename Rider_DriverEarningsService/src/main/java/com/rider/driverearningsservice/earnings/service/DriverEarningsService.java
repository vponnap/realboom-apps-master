package com.rider.driverearningsservice.earnings.service;

import com.rider.driverearningsservice.client.CustomerServiceClient;
import com.rider.driverearningsservice.client.DispatchServiceClient;
import com.rider.driverearningsservice.client.RideServiceClient;
import com.rider.driverearningsservice.client.dto.DriverRatingSummary;
import com.rider.driverearningsservice.client.dto.RideStatuses;
import com.rider.driverearningsservice.client.dto.RideSummary;
import com.rider.driverearningsservice.earnings.EarningsConstants;
import com.rider.driverearningsservice.earnings.dto.DriverEarningsResponse;
import com.rider.driverearningsservice.earnings.dto.DriverPaymentResponse;
import com.rider.driverearningsservice.earnings.dto.DriverPerformanceResponse;
import com.rider.driverearningsservice.earnings.dto.DriverTripTodayResponse;
import com.rider.driverearningsservice.shared.concurrent.ParallelCalls;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Ported from Rider_BookingsAPI's DriverEarningsService, rebuilt against
 * Rider_RideService's ride history (via EarningsCalculator/RideServiceClient) instead of a
 * locally-owned DriverPayment/TripHistory ledger.
 */
@Service
@RequiredArgsConstructor
public class DriverEarningsService {

    private final RideServiceClient rideServiceClient;
    private final CustomerServiceClient customerServiceClient;
    private final DispatchServiceClient dispatchServiceClient;
    private final EarningsCalculator calculator;

    public DriverEarningsResponse getDriverEarnings(String driverId, String authorizationHeader) {
        List<RideSummary> completed = calculator.completedRides(driverId, authorizationHeader);

        List<RideSummary> daily = completed.stream()
                .filter(r -> calculator.isOnOrAfter(r, calculator.startOfToday())).toList();
        List<RideSummary> weekly = completed.stream()
                .filter(r -> calculator.isOnOrAfter(r, calculator.startOfWeek())).toList();
        List<RideSummary> monthly = completed.stream()
                .filter(r -> calculator.isOnOrAfter(r, calculator.startOfMonth())).toList();

        BigDecimal grossDaily = calculator.grossSum(daily);
        BigDecimal grossWeekly = calculator.grossSum(weekly);
        BigDecimal grossMonthly = calculator.grossSum(monthly);

        BigDecimal netDaily = calculator.netSum(daily);
        BigDecimal netWeekly = calculator.netSum(weekly);
        BigDecimal netMonthly = calculator.netSum(monthly);

        BigDecimal platformFeeMonthly = calculator.platformFeeSum(monthly);
        // Same ride page as above: one Ride call per request instead of two.
        BigDecimal availableForPayout = calculator.availableForPayoutFrom(driverId, completed);

        // Rides whose split Ride has not fixed yet: shown as pending, never given an estimated net.
        BigDecimal pendingDaily = calculator.grossSum(calculator.pendingSplit(daily));
        BigDecimal pendingWeekly = calculator.grossSum(calculator.pendingSplit(weekly));
        BigDecimal pendingMonthly = calculator.grossSum(calculator.pendingSplit(monthly));

        return new DriverEarningsResponse(
                calculator.money(grossDaily), calculator.money(grossWeekly), calculator.money(grossMonthly),
                calculator.money(netDaily), calculator.money(netWeekly), calculator.money(netMonthly),
                calculator.money(platformFeeMonthly), calculator.money(availableForPayout),
                calculator.money(pendingDaily), calculator.money(pendingWeekly), calculator.money(pendingMonthly),
                calculator.pendingSplit(completed).size()
        );
    }

    public List<DriverTripTodayResponse> getDriverTripsToday(String driverId, String authorizationHeader) {
        return calculator.completedRides(driverId, authorizationHeader).stream()
                .filter(r -> calculator.isOnOrAfter(r, calculator.startOfToday()))
                .map(r -> new DriverTripTodayResponse(r.id(), r.status(), r.chargedMoney(calculator.currency())))
                .toList();
    }

    /** Same gross-amount-only shape as the monolith's /driver/{driverId}/payments. */
    public List<DriverPaymentResponse> getDriverPayments(String driverId, String authorizationHeader) {
        return calculator.completedRides(driverId, authorizationHeader).stream()
                .sorted(Comparator.comparing(RideSummary::createdAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(EarningsConstants.RECENT_PAYMENTS_LIMIT)
                .map(r -> new DriverPaymentResponse(r.id(), r.id(), r.chargedMoney(calculator.currency()), r.createdAt()))
                .toList();
    }

    /**
     * Rides, rating and acceptance come from three services that do not depend on each other, so they are fetched in
     * parallel on virtual threads (each with the request's correlation id and organization, see {@link ParallelCalls}).
     * Results are read back in the old call order, so a failure surfaces the same exception as before.
     */
    public DriverPerformanceResponse getDriverPerformance(String driverId, String authorizationHeader) {
        List<RideSummary> all;
        DriverRatingSummary ratingSummary;
        double rawAcceptanceRate;
        try (ExecutorService calls = Executors.newVirtualThreadPerTaskExecutor()) {
            Future<List<RideSummary>> rides = calls.submit(ParallelCalls.inRequestContext(
                    () -> rideServiceClient.getDriverRideHistory(driverId, authorizationHeader)));
            Future<DriverRatingSummary> rating = calls.submit(ParallelCalls.inRequestContext(
                    () -> customerServiceClient.getDriverRatingSummary(driverId, authorizationHeader)));
            Future<Double> acceptance = calls.submit(ParallelCalls.inRequestContext(
                    () -> dispatchServiceClient.getAcceptanceRate(driverId)));
            all = ParallelCalls.join(rides);
            ratingSummary = ParallelCalls.join(rating);
            rawAcceptanceRate = ParallelCalls.join(acceptance);
        }
        long completedTrips = all.stream().filter(r -> RideStatuses.COMPLETED_LIKE.contains(r.status())).count();
        long cancelledTrips = all.stream().filter(r -> RideStatuses.CANCELLED.equals(r.status())).count();
        double acceptanceRate = rawAcceptanceRate * EarningsConstants.ACCEPTANCE_RATE_PERCENT_FACTOR;

        return new DriverPerformanceResponse(
                ratingSummary.averageRating(),
                ratingSummary.ratingCount(),
                completedTrips,
                cancelledTrips,
                calculator.roundRate(acceptanceRate)
        );
    }
}
