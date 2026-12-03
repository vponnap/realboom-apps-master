package com.rider.driverearningsservice.earnings.service;


import com.rider.driverearningsservice.shared.money.Money;
import com.rider.driverearningsservice.client.CustomerServiceClient;
import com.rider.driverearningsservice.client.DispatchServiceClient;
import com.rider.driverearningsservice.client.RideServiceClient;
import com.rider.driverearningsservice.client.dto.DriverRatingSummary;
import com.rider.driverearningsservice.client.dto.RideSummary;
import com.rider.driverearningsservice.payout.repository.DriverPayoutRepository;
import com.rider.driverearningsservice.shared.exception.UpstreamServiceException;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.TenantIdPropagation;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Uses the real {@link EarningsCalculator} over mocked clients/repository so the money math is exercised end to end. */
class DriverEarningsServiceTest {

    private final RideServiceClient rideClient = mock(RideServiceClient.class);
    private final CustomerServiceClient customerClient = mock(CustomerServiceClient.class);
    private final DispatchServiceClient dispatchClient = mock(DispatchServiceClient.class);
    private final DriverPayoutRepository payoutRepository = mock(DriverPayoutRepository.class);
    private final EarningsCalculator calculator =
            new EarningsCalculator(rideClient, payoutRepository, new DriverEarningsProperties());
    private final DriverEarningsService service =
            new DriverEarningsService(rideClient, customerClient, dispatchClient, calculator);

    private static RideSummary ride(String id, String status, String fare, LocalDateTime createdAt) {
        return new RideSummary(id, status, "d1", null, fare == null ? null : Money.of(new BigDecimal(fare), "INR"),
                createdAt == null ? null : createdAt.toString(), null);
    }

    private static RideSummary splitRide(String id, String fare, String driverShare, LocalDateTime createdAt) {
        return new RideSummary(id, "CLOSED", "d1", null, Money.of(new BigDecimal(fare), "INR"),
                createdAt == null ? null : createdAt.toString(), driverShare == null ? null : Money.of(new BigDecimal(driverShare), "INR"));
    }

    @Test
    void earningsByPeriodUseEachRidesOwnSplit() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime today = LocalDate.now().atStartOfDay().plusSeconds(1);
        // 40 days ago is outside day/week/month but inside all-time (payout availability)
        LocalDateTime old = now.minusDays(40);
        when(rideClient.getDriverRideHistory("d1", "Bearer t")).thenReturn(List.of(
                splitRide("r1", "100.00", "85.00", today),
                splitRide("r2", "50.00", "40.00", old),
                ride("r3", "CANCELLED", "999.00", today),
                splitRide("r4", "10.00", "9.00", null)));
        when(payoutRepository.sumCompletedAmountByDriverId("d1")).thenReturn(new BigDecimal("20.00"));

        var res = service.getDriverEarnings("d1", "Bearer t");

        assertThat(res.daily_earnings().value()).isEqualByComparingTo("100.00");
        assertThat(res.daily_earnings().code()).isEqualTo("INR");
        assertThat(res.net_daily_earnings().value()).isEqualByComparingTo("85.00");
        assertThat(res.monthly_earnings().value()).isGreaterThanOrEqualTo(res.daily_earnings().value());
        assertThat(res.weekly_earnings().value()).isGreaterThanOrEqualTo(res.daily_earnings().value());
        assertThat(res.platform_fee_monthly().value())
                .isEqualByComparingTo(res.monthly_earnings().value().subtract(res.net_monthly_earnings().value()));
        // all-time net 85 + 40 + 9 (undated ride still counts in history) = 134 - 20 payouts = 114
        assertThat(res.available_for_payout().value()).isEqualByComparingTo("114.00");
        assertThat(res.pending_split_daily().value()).isEqualByComparingTo("0.00");
        assertThat(res.pending_split_monthly().value()).isEqualByComparingTo("0.00");
        assertThat(res.pending_split_rides()).isZero();
        // the history page is fetched once per request and reused for the payout figure
        verify(rideClient, times(1)).getDriverRideHistory("d1", "Bearer t");
    }

    @Test
    void aRideWithoutASplitIsShownAsPendingNeverGivenAnEstimatedNet() {
        LocalDateTime today = LocalDate.now().atStartOfDay().plusSeconds(1);
        when(rideClient.getDriverRideHistory("d1", "Bearer t")).thenReturn(List.of(
                splitRide("r1", "100.00", "85.00", today),
                splitRide("r2", "200.00", null, today)));
        when(payoutRepository.sumCompletedAmountByDriverId("d1")).thenReturn(BigDecimal.ZERO);

        var res = service.getDriverEarnings("d1", "Bearer t");

        assertThat(res.daily_earnings().value()).as("gross still includes the pending ride").isEqualByComparingTo("300.00");
        assertThat(res.net_daily_earnings().value()).as("only the fixed share").isEqualByComparingTo("85.00");
        assertThat(res.platform_fee_monthly().value()).as("only the split ride's fee").isEqualByComparingTo("15.00");
        assertThat(res.pending_split_daily()).isEqualTo(Money.of(new BigDecimal("200.00"), "INR"));
        assertThat(res.pending_split_weekly().value()).isEqualByComparingTo("200.00");
        assertThat(res.pending_split_monthly().value()).isEqualByComparingTo("200.00");
        assertThat(res.pending_split_rides()).isEqualTo(1);
        assertThat(res.available_for_payout().value()).as("pending rides are not payable yet").isEqualByComparingTo("85.00");
    }

    @Test
    void availableForPayoutNeverGoesNegative() {
        when(rideClient.getDriverRideHistory("d1", null)).thenReturn(List.of(ride("r1", "CLOSED", "10.00", LocalDateTime.now())));
        when(payoutRepository.sumCompletedAmountByDriverId("d1")).thenReturn(new BigDecimal("500.00"));

        assertThat(service.getDriverEarnings("d1", null).available_for_payout().value()).isEqualByComparingTo("0.00");
    }

    @Test
    void tripsTodayOnlyListsCompletedRidesFromToday() {
        LocalDateTime today = LocalDate.now().atStartOfDay().plusSeconds(1);
        when(rideClient.getDriverRideHistory("d1", null)).thenReturn(List.of(
                ride("r1", "CLOSED", "70.00", today),
                ride("r2", "CLOSED", "30.00", today.minusDays(3)),
                ride("r3", "CANCELLED", "30.00", today)));

        var trips = service.getDriverTripsToday("d1", null);

        assertThat(trips).hasSize(1);
        assertThat(trips.get(0).rideId()).isEqualTo("r1");
        assertThat(trips.get(0).fareAmount()).isEqualTo(Money.of(new BigDecimal("70.00"), "INR"));
    }

    @Test
    void paymentsAreNewestFirstAndCappedWithNullDatesLast() {
        List<RideSummary> rides = new ArrayList<>();
        LocalDateTime base = LocalDateTime.of(2026, 1, 1, 0, 0);
        for (int i = 0; i < 120; i++) {
            rides.add(ride("r" + i, "CLOSED", "1.00", base.plusMinutes(i)));
        }
        rides.add(ride("undated", "CLOSED", "1.00", null));
        when(rideClient.getDriverRideHistory("d1", null)).thenReturn(rides);

        var payments = service.getDriverPayments("d1", null);

        assertThat(payments).hasSize(100);
        assertThat(payments.get(0).rideId()).isEqualTo("r119");
        assertThat(payments).noneMatch(p -> p.rideId().equals("undated"));
    }

    @Test
    void performanceCombinesRidesRatingAndAcceptance() {
        when(rideClient.getDriverRideHistory("d1", "Bearer t")).thenReturn(List.of(
                ride("r1", "CLOSED", "1", null), ride("r2", "PAYMENT_PENDING", "1", null),
                ride("r3", "CANCELLED", "1", null), ride("r4", "REQUESTED", "1", null)));
        when(customerClient.getDriverRatingSummary("d1", "Bearer t")).thenReturn(new DriverRatingSummary("d1", 4.6, 12));
        when(dispatchClient.getAcceptanceRate("d1")).thenReturn(0.8333);

        var perf = service.getDriverPerformance("d1", "Bearer t");

        assertThat(perf.completedTrips()).isEqualTo(2);
        assertThat(perf.cancelledTrips()).isEqualTo(1);
        assertThat(perf.averageRating()).isEqualTo(4.6);
        assertThat(perf.feedbackCount()).isEqualTo(12);
        assertThat(perf.acceptanceRate()).isEqualTo(83.33);
    }

    @Test
    void performanceCallsRunInParallelAndCarryTheRequestCorrelationAndTenant() throws Exception {
        // each call waits until all three are in flight, which only completes if they run at the same time
        CountDownLatch allInFlight = new CountDownLatch(3);
        Map<String, String> seen = new ConcurrentHashMap<>();
        when(rideClient.getDriverRideHistory("d1", "Bearer t")).thenAnswer(inv -> {
            record(seen, "ride", allInFlight);
            return List.of(ride("r1", "CLOSED", "1", null));
        });
        when(customerClient.getDriverRatingSummary("d1", "Bearer t")).thenAnswer(inv -> {
            record(seen, "rating", allInFlight);
            return new DriverRatingSummary("d1", 4.0, 3);
        });
        when(dispatchClient.getAcceptanceRate("d1")).thenAnswer(inv -> {
            record(seen, "dispatch", allInFlight);
            return 0.5;
        });
        MDC.put(CorrelationIdPropagation.MDC_KEY, "corr-1");
        MDC.put(TenantIdPropagation.MDC_KEY, "org-a");
        try {
            var perf = service.getDriverPerformance("d1", "Bearer t");

            assertThat(perf.completedTrips()).isEqualTo(1);
            assertThat(perf.acceptanceRate()).isEqualTo(50.0);
        } finally {
            MDC.clear();
        }
        assertThat(seen).containsOnly(
                Map.entry("ride", "corr-1/org-a/parallel"),
                Map.entry("rating", "corr-1/org-a/parallel"),
                Map.entry("dispatch", "corr-1/org-a/parallel"));
    }

    private static void record(Map<String, String> seen, String call, CountDownLatch allInFlight) throws InterruptedException {
        allInFlight.countDown();
        boolean parallel = allInFlight.await(10, TimeUnit.SECONDS);
        seen.put(call, MDC.get(CorrelationIdPropagation.MDC_KEY) + "/" + MDC.get(TenantIdPropagation.MDC_KEY)
                + "/" + (parallel ? "parallel" : "sequential"));
    }

    @Test
    void performanceFailureOfALaterCallIsPropagatedUnchanged() {
        when(rideClient.getDriverRideHistory("d1", null)).thenReturn(List.of());
        when(customerClient.getDriverRatingSummary("d1", null)).thenThrow(new UpstreamServiceException("ratings down"));
        when(dispatchClient.getAcceptanceRate("d1")).thenReturn(0.5);

        assertThatThrownBy(() -> service.getDriverPerformance("d1", null))
                .isInstanceOf(UpstreamServiceException.class).hasMessage("ratings down");
    }

    @Test
    void upstreamFailureIsPropagatedNotSwallowed() {
        when(rideClient.getDriverRideHistory("d1", null)).thenThrow(new UpstreamServiceException("ride down"));
        assertThatThrownBy(() -> service.getDriverEarnings("d1", null)).isInstanceOf(UpstreamServiceException.class);
        assertThatThrownBy(() -> service.getDriverPerformance("d1", null)).isInstanceOf(UpstreamServiceException.class);
    }
}
