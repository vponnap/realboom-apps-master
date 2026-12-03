package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.WalletRejectedException;
import com.rider.rideservice.client.WalletServiceClient;
import com.rider.rideservice.client.dto.WalletRideSettlementRequest;
import com.rider.rideservice.config.RideWalletProperties;
import com.rider.rideservice.dto.PaymentResultRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.repository.RideRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Which rides are charged, how the fare is split, and what happens when the wallet refuses or is down. */
class RideWalletSettlementServiceTest {

    private final RideRequestRepository rides = mock(RideRequestRepository.class);
    private final WalletServiceClient wallet = mock(WalletServiceClient.class);
    private final RideService rideService = mock(RideService.class);
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 10, 31, 10, 0);
    private final Clock clock = Clock.fixed(Instant.parse("2026-10-31T10:00:00Z"), ZoneOffset.UTC);
    private final RideWalletProperties properties = new RideWalletProperties();
    private final RideSaleLedgerService sales = mock(RideSaleLedgerService.class);
    private RideWalletSettlementService service;

    @BeforeEach
    void setUp() {
        service = new RideWalletSettlementService(rides, wallet, rideService, properties, clock,
                new RideSplitService(rides, new RideFeeSource(TenPercentPlan.client(), properties, clock), new RideSplitProperties(), clock), sales);
    }

    private RideRequestEntity ride(String id, String finalFare, String estimatedFare) {
        return RideRequestEntity.builder().id(id).customerId("cust-" + id).driverId("driver-" + id).tenantId("org-a")
                .finalFare(finalFare == null ? null : new BigDecimal(finalFare))
                .estimatedFare(estimatedFare == null ? null : new BigDecimal(estimatedFare)).build();
    }

    private void pending(RideRequestEntity... found) {
        when(rides.findWalletRidesDueForSettlement(any(), any(), any(), anyInt())).thenReturn(List.of(found));
    }

    private PaymentResultRequest resultOf(String rideId) {
        ArgumentCaptor<PaymentResultRequest> result = ArgumentCaptor.forClass(PaymentResultRequest.class);
        verify(rideService).applyPaymentResult(eq(rideId), result.capture());
        return result.getValue();
    }

    @Test
    void looksOnlyForWalletRidesDueNowInsideTheWindow() {
        pending();

        service.settlePendingRides();

        verify(rides).findWalletRidesDueForSettlement(LocalDateTime.of(2026, 10, 29, 10, 0),
                Instant.parse("2026-10-29T10:00:00Z"), LocalDateTime.of(2026, 10, 31, 10, 0), 50);
    }

    @Test
    void settlesTheFareTenPercentToThePlatformInTheRidesOrganizationThenClosesTheRide() {
        pending(ride("r1", "250", "200"));

        service.settlePendingRides();

        ArgumentCaptor<WalletRideSettlementRequest> sent = ArgumentCaptor.forClass(WalletRideSettlementRequest.class);
        verify(wallet).settleRide(eq("org-a"), sent.capture(), eq("ride-settlement:r1"));
        assertThat(sent.getValue()).isEqualTo(new WalletRideSettlementRequest("cust-r1", "driver-r1", "BESTRIDE_RIDER_APP",
                new Money("INR", new BigDecimal("250.00")), new Money("INR", new BigDecimal("25.00")), "RIDE", "r1", "Ride r1"));
        assertThat(resultOf("r1").status()).isEqualTo("COMPLETED");
        assertThat(resultOf("r1").paymentId()).isEqualTo("WALLET-r1");
    }

    @Test
    void fallsBackToTheEstimatedFare() {
        pending(ride("r1", null, "120"));

        service.settlePendingRides();

        ArgumentCaptor<WalletRideSettlementRequest> sent = ArgumentCaptor.forClass(WalletRideSettlementRequest.class);
        verify(wallet).settleRide(any(), sent.capture(), any());
        assertThat(sent.getValue().amount()).isEqualTo(new Money("INR", new BigDecimal("120.00")));
        assertThat(sent.getValue().platformFee()).isEqualTo(new Money("INR", new BigDecimal("12.00")));
    }

    @Test
    void aRideWithNoChargeIsPaidWithoutTouchingTheWallet() {
        pending(ride("r1", "0", null));

        service.settlePendingRides();

        verify(wallet, never()).settleRide(any(), any(), any());
        assertThat(resultOf("r1").status()).isEqualTo("COMPLETED");
    }

    @Test
    void notEnoughCreditsFailsThePaymentAndCarriesOnWithTheNextRide() {
        pending(ride("r1", "250", null), ride("r2", "100", null));
        doThrow(new WalletRejectedException("INSUFFICIENT_BALANCE", "no"))
                .when(wallet).settleRide(any(), any(), eq("ride-settlement:r1"));

        service.settlePendingRides();

        assertThat(resultOf("r1").status()).isEqualTo("FAILED");
        assertThat(resultOf("r2").status()).isEqualTo("COMPLETED");
    }

    @Test
    void aRefusalThatCanClearUpLeavesTheRideWaiting() {
        pending(ride("r1", "250", null));
        doThrow(new WalletRejectedException("APP_NOT_ENABLED", "no")).when(wallet).settleRide(any(), any(), any());

        service.settlePendingRides();

        verify(rideService, never()).applyPaymentResult(any(), any());
    }

    @Test
    void aWalletOutageLeavesEveryRideWaitingAndEndsTheRun() {
        pending(ride("r1", "250", null), ride("r2", "100", null));
        doThrow(new DownstreamUnavailableException("wallet-service", DownstreamUnavailableException.Reason.TIMEOUT, null))
                .when(wallet).settleRide(any(), any(), any());

        service.settlePendingRides();

        verify(wallet).settleRide(any(), any(), eq("ride-settlement:r1"));
        verify(wallet, never()).settleRide(any(), any(), eq("ride-settlement:r2"));
        verify(rideService, never()).applyPaymentResult(any(), any());
    }

    @Test
    void theRideThatRanIntoAnOutageBacksOffAndTheRidesBehindItDoNot() {
        pending(ride("r1", "250", null), ride("r2", "100", null));
        doThrow(new DownstreamUnavailableException("wallet-service", DownstreamUnavailableException.Reason.TIMEOUT, null))
                .when(wallet).settleRide(any(), any(), any());

        service.settlePendingRides();

        verify(rides).deferSettlement("r1", NOW.plusSeconds(30));
        verify(rides, never()).deferSettlement(eq("r2"), any());
    }

    @Test
    void aRefusalThatCanClearUpBacksOffAndTheNextRideIsStillTried() {
        pending(ride("r1", "250", null), ride("r2", "100", null));
        doThrow(new WalletRejectedException("APP_NOT_ENABLED", "no")).when(wallet).settleRide(any(), any(), eq("ride-settlement:r1"));

        service.settlePendingRides();

        verify(rides).deferSettlement("r1", NOW.plusSeconds(30));
        assertThat(resultOf("r2").status()).isEqualTo("COMPLETED");
    }

    @Test
    void eachFailureWaitsLongerUpToTheConfiguredMaximum() {
        RideRequestEntity twice = ride("r1", "250", null);
        twice.setSettlementAttempts(2);
        RideRequestEntity often = ride("r2", "250", null);
        often.setSettlementAttempts(40);
        pending(twice, often);
        doThrow(new WalletRejectedException("APP_NOT_ENABLED", "no")).when(wallet).settleRide(any(), any(), any());

        service.settlePendingRides();

        verify(rides).deferSettlement("r1", NOW.plusMinutes(2));
        verify(rides).deferSettlement("r2", NOW.plusMinutes(10));
    }

    @Test
    void aRideClosedAfterTheWalletPaidStillBacksOffAndTheKeyMakesTheRetrySafe() {
        pending(ride("r1", "250", null));
        doThrow(new IllegalStateException("lock busy")).when(rideService).applyPaymentResult(eq("r1"), any());

        service.settlePendingRides();

        verify(wallet).settleRide(any(), any(), eq("ride-settlement:r1"));
        verify(rides).deferSettlement("r1", NOW.plusSeconds(30));
    }

    @Test
    void aRideThatSettlesOrIsRefusedForGoodDoesNotBackOff() {
        pending(ride("r1", "250", null), ride("r2", "100", null));
        doThrow(new WalletRejectedException("INSUFFICIENT_BALANCE", "no"))
                .when(wallet).settleRide(any(), any(), eq("ride-settlement:r1"));

        service.settlePendingRides();

        verify(rides, never()).deferSettlement(any(), any());
    }

    @Test
    void aRunStopsStartingRidesOnceItsTimeBudgetIsSpent() {
        java.util.concurrent.atomic.AtomicReference<Instant> time =
                new java.util.concurrent.atomic.AtomicReference<>(Instant.parse("2026-10-31T10:00:00Z"));
        Clock moving = new Clock() {
            @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public Instant instant() { return time.get(); }
        };
        service = new RideWalletSettlementService(rides, wallet, rideService, properties, moving,
                new RideSplitService(rides, new RideFeeSource(TenPercentPlan.client(), properties, moving), new RideSplitProperties(), moving), sales);
        pending(ride("r1", "250", null), ride("r2", "100", null), ride("r3", "100", null));
        // each wallet call takes 50 s: r1 and r2 fit in the 90 s budget, r3 waits for the next run
        org.mockito.Mockito.doAnswer(call -> {
            time.set(time.get().plusSeconds(50));
            return null;
        }).when(wallet).settleRide(any(), any(), any());

        service.settlePendingRides();

        verify(wallet).settleRide(any(), any(), eq("ride-settlement:r1"));
        verify(wallet).settleRide(any(), any(), eq("ride-settlement:r2"));
        verify(wallet, never()).settleRide(any(), any(), eq("ride-settlement:r3"));
        verify(rides, never()).deferSettlement(eq("r3"), any());
    }

    @Test
    void theRunBudgetEndsWellInsideTheSchedulerLock() throws Exception {
        java.time.Duration lock = java.time.Duration.parse(RideWalletSettlementScheduler.class.getMethod("run")
                .getAnnotation(net.javacrumbs.shedlock.spring.annotation.SchedulerLock.class).lockAtMostFor());

        assertThat(properties.getSettlementRunBudget().plusSeconds(20)).isLessThan(lock);
    }

    @Test
    void aBackoffThatCannotBeStoredDoesNotStopTheRun() {
        pending(ride("r1", "250", null), ride("r2", "100", null));
        doThrow(new WalletRejectedException("APP_NOT_ENABLED", "no")).when(wallet).settleRide(any(), any(), eq("ride-settlement:r1"));
        when(rides.deferSettlement(any(), any())).thenThrow(new IllegalStateException("database down"));

        service.settlePendingRides();

        assertThat(resultOf("r2").status()).isEqualTo("COMPLETED");
    }

    @Test
    void aRideWithNoFareAtAll_isNeverSettledAsPaid_itBacksOffForAnAdministrator() {
        pending(ride("r1", null, null), ride("r2", "100", null));

        service.settlePendingRides();

        verify(wallet, never()).settleRide(any(), org.mockito.ArgumentMatchers.argThat(
                (WalletRideSettlementRequest req) -> "r1".equals(req.referenceId())), any());
        verify(rideService, never()).applyPaymentResult(eq("r1"), any());
        verify(rides).deferSettlement(eq("r1"), any());
        assertThat(resultOf("r2").status()).isEqualTo("COMPLETED");
    }

    @Test
    void withTheSaleJournalAWalletRideIsPaidByItsOneSaleJournalNotTheDirectSettlement() {
        RideRequestEntity ride = ride("r9", "100", null);
        pending(ride);
        when(sales.settlesWalletRides(ride)).thenReturn(true);
        when(sales.payWalletRide(ride)).thenReturn(com.rider.rideservice.client.SaleLedgerClient.Outcome.BOOKED);

        service.settlePendingRides();

        org.mockito.Mockito.verifyNoInteractions(wallet);
        assertThat(ride.getDriverShare()).as("the fixed split goes with the sale").isEqualByComparingTo("90.00");
        assertThat(resultOf("r9").status()).isEqualTo("COMPLETED");
    }

    @Test
    void withTheSaleJournalARefusedPaymentFailsAndNoPlanBacksOff() {
        RideRequestEntity broke = ride("r10", "100", null);
        RideRequestEntity noPlan = ride("r11", "100", null);
        pending(broke, noPlan);
        when(sales.settlesWalletRides(any())).thenReturn(true);
        when(sales.payWalletRide(broke)).thenReturn(com.rider.rideservice.client.SaleLedgerClient.Outcome.SALE_REFUSED);
        when(sales.payWalletRide(noPlan)).thenReturn(com.rider.rideservice.client.SaleLedgerClient.Outcome.REFUSED);

        service.settlePendingRides();

        assertThat(resultOf("r10").status()).isEqualTo("FAILED");
        verify(rides).deferSettlement(eq("r11"), any());
        verify(rideService, org.mockito.Mockito.never()).applyPaymentResult(eq("r11"), any());
    }

    @Test
    void withTheSaleJournalANotBookedAnswerNeverCompletesTheRideItBacksOffAndTheNextRideIsStillTried() {
        RideRequestEntity disabled = ride("r12", "100", null);
        RideRequestEntity booked = ride("r13", "100", null);
        disabled.setSettlementAttempts(2);
        pending(disabled, booked);
        when(sales.settlesWalletRides(any())).thenReturn(true);
        when(sales.payWalletRide(disabled)).thenReturn(com.rider.rideservice.client.SaleLedgerClient.Outcome.NOT_BOOKED);
        when(sales.payWalletRide(booked)).thenReturn(com.rider.rideservice.client.SaleLedgerClient.Outcome.BOOKED);

        service.settlePendingRides();

        verify(rideService, never()).applyPaymentResult(eq("r12"), any());
        // the usual backoff: after two earlier failures the 30-second base is doubled twice
        verify(rides).deferSettlement("r12", NOW.plusMinutes(2));
        org.mockito.Mockito.verifyNoInteractions(wallet);
        assertThat(resultOf("r13").status()).isEqualTo("COMPLETED");
        verify(rides, never()).deferSettlement(eq("r13"), any());
    }
}
