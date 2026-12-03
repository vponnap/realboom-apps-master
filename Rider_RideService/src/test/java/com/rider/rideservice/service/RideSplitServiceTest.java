package com.rider.rideservice.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.shared.exception.RideRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RideSplitServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    private RideRequestRepository rides;
    private RideFeeSource fees;
    private RideSplitService service;

    @BeforeEach
    void setUp() {
        rides = mock(RideRequestRepository.class);
        fees = mock(RideFeeSource.class);
        service = new RideSplitService(rides, fees, new RideSplitProperties(), CLOCK);
    }

    private static RideRequestEntity ride(String id, String fare) {
        return RideRequestEntity.builder().id(id).tenantId("org-a").driverId("d1").status(RideStatus.PAYMENT_PENDING)
                .finalFare(fare == null ? null : new BigDecimal(fare)).build();
    }

    private static RideFareSplit planSplit() {
        return new RideFareSplit(new BigDecimal("100.00"), new BigDecimal("15.00"), new BigDecimal("85.00"), "plan-1", 2);
    }

    @Test
    void aStoredSplitIsReturnedWithoutAskingTheRule() {
        RideRequestEntity ride = ride("r1", "100.00");
        ride.setPlatformFee(new BigDecimal("12.00"));
        ride.setDriverShare(new BigDecimal("88.00"));
        ride.setFeePlanId("plan-9");
        ride.setFeePlanVersion(4);

        RideFareSplit split = service.splitOf(ride);

        assertThat(split).isEqualTo(new RideFareSplit(new BigDecimal("100.00"), new BigDecimal("12.00"), new BigDecimal("88.00"), "plan-9", 4));
        verifyNoInteractions(fees);
        verify(rides, never()).fixSplit(anyString(), any(), any(), any(), any(), any());
    }

    @Test
    void aMissingSplitIsDecidedByTheRuleAndStored() {
        RideRequestEntity ride = ride("r1", "100.00");
        when(fees.splitOf(ride, new BigDecimal("100.00"))).thenReturn(planSplit());
        when(rides.fixSplit("r1", new BigDecimal("15.00"), new BigDecimal("85.00"), "plan-1", 2, NOW)).thenReturn(1);

        assertThat(service.splitOf(ride)).isEqualTo(planSplit());
        verify(rides).fixSplit("r1", new BigDecimal("15.00"), new BigDecimal("85.00"), "plan-1", 2, NOW);
    }

    @Test
    void whenAnotherCallerFixedItFirstItsSplitWins() {
        RideRequestEntity ride = ride("r1", "100.00");
        when(fees.splitOf(any(), any())).thenReturn(planSplit());
        when(rides.fixSplit(anyString(), any(), any(), any(), any(), any())).thenReturn(0);
        RideRequestEntity winner = ride("r1", "100.00");
        winner.setPlatformFee(new BigDecimal("10.00"));
        winner.setDriverShare(new BigDecimal("90.00"));
        when(rides.findById("r1")).thenReturn(Optional.of(winner));

        RideFareSplit split = service.splitOf(ride);

        assertThat(split.driverShare()).isEqualByComparingTo("90.00");
        assertThat(split.platformFee()).isEqualByComparingTo("10.00");
        assertThat(split.planId()).isNull();
    }

    @Test
    void aFreeRideTakesNoFeeAndNeedsNoRule() {
        RideRequestEntity ride = ride("r1", "0");
        when(rides.fixSplit(anyString(), any(), any(), any(), any(), any())).thenReturn(1);

        RideFareSplit split = service.splitOf(ride);

        assertThat(split.platformFee()).isEqualByComparingTo("0");
        assertThat(split.driverShare()).isEqualByComparingTo("0");
        verifyNoInteractions(fees);
    }

    @Test
    void aRideWithNoFareIsRefused() {
        assertThatThrownBy(() -> service.splitOf(ride("r1", null))).isInstanceOf(RideRuleException.class);
        verifyNoInteractions(fees);
    }

    @Test
    void byIdOnlyAFinishedVisibleRideHasASplit() {
        RideRequestEntity driving = ride("driving", "100.00");
        driving.setStatus(RideStatus.RIDE_STARTED);
        when(rides.findById("driving")).thenReturn(Optional.of(driving));
        when(rides.findById("other-org")).thenReturn(Optional.empty());

        assertThat(service.splitOf("driving")).isEmpty();
        assertThat(service.splitOf("other-org")).isEmpty();
        verifyNoInteractions(fees);
    }

    @Test
    void byIdAFinishedRideGetsItsSplit() {
        RideRequestEntity ride = ride("r1", "100.00");
        when(rides.findById("r1")).thenReturn(Optional.of(ride));
        when(fees.splitOf(any(), any())).thenReturn(planSplit());
        when(rides.fixSplit(anyString(), any(), any(), any(), any(), any())).thenReturn(1);

        assertThat(service.splitOf("r1")).contains(planSplit());
    }

    @Test
    void theBackgroundFillSkipsRidesWithNoPlanAndCountsTheRest() {
        RideRequestEntity noPlan = ride("no-plan", "100.00");
        RideRequestEntity ok = ride("ok", "100.00");
        when(rides.findCompletedWithoutSplit(eq(NOW.minusDays(7)), eq(50))).thenReturn(List.of(noPlan, ok));
        when(fees.splitOf(eq(noPlan), any())).thenThrow(new RideSplitUnavailableException(RideSplitUnavailableException.Reason.NO_PLAN, "no plan"));
        when(fees.splitOf(eq(ok), any())).thenReturn(planSplit());
        when(rides.fixSplit(eq("ok"), any(), any(), any(), any(), any())).thenReturn(1);

        assertThat(service.fillMissing()).isEqualTo(1);
        verify(rides).fixSplit(eq("ok"), any(), any(), any(), any(), any());
        verify(rides, never()).fixSplit(eq("no-plan"), any(), any(), any(), any(), any());
    }

    @Test
    void theBackgroundFillStopsWhenTheFranchiseServiceIsDown() {
        RideRequestEntity first = ride("first", "100.00");
        RideRequestEntity second = ride("second", "100.00");
        when(rides.findCompletedWithoutSplit(any(), anyInt())).thenReturn(List.of(first, second));
        when(fees.splitOf(eq(first), any())).thenThrow(new DownstreamUnavailableException("franchise", DownstreamUnavailableException.Reason.TIMEOUT, null));

        assertThat(service.fillMissing()).isZero();
        verify(fees, never()).splitOf(eq(second), any());
    }

    @Test
    void noSplitAvailableMeansNoSplitStoredNeverAFixedFee() {
        RideSplitService real = new RideSplitService(rides, new RideFeeSource(mock(com.rider.rideservice.client.SaleSplitClient.class),
                new com.rider.rideservice.config.RideWalletProperties(), CLOCK), new RideSplitProperties(), CLOCK);
        RideRequestEntity noPlan = ride("no-plan", "100.00");
        RideRequestEntity noOrganization = ride("no-org", "100.00");
        noOrganization.setTenantId(null);

        assertThatThrownBy(() -> real.splitOf(noPlan)).isInstanceOfSatisfying(RideSplitUnavailableException.class,
                e -> assertThat(e.reason()).isEqualTo(RideSplitUnavailableException.Reason.NO_PLAN));
        assertThatThrownBy(() -> real.splitOf(noOrganization)).isInstanceOfSatisfying(RideSplitUnavailableException.class,
                e -> assertThat(e.reason()).isEqualTo(RideSplitUnavailableException.Reason.NO_ORGANIZATION));
        verify(rides, never()).fixSplit(anyString(), any(), any(), any(), any(), any());
    }
}
