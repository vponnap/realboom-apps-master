package com.rider.rideservice.service;

import com.rider.rideservice.entity.RideRequestEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** The waiting-charge formula of the contract: started minutes beyond the free ones, times the rate, folded in once. */
class WaitingChargesTest {

    private static final Instant ARRIVED = Instant.parse("2026-11-08T10:00:00Z");

    @Test
    void minutesAreStartedMinutesBeyondTheFreeOnes() {
        assertThat(WaitingCharges.waitingMinutes(ARRIVED, ARRIVED.plusSeconds(180), 3)).isZero();
        assertThat(WaitingCharges.waitingMinutes(ARRIVED, ARRIVED.plusSeconds(181), 3)).isEqualTo(1);
        assertThat(WaitingCharges.waitingMinutes(ARRIVED, ARRIVED.plusSeconds(300), 3)).isEqualTo(2);
        assertThat(WaitingCharges.waitingMinutes(ARRIVED, ARRIVED.plusSeconds(301), 3)).isEqualTo(3);
        assertThat(WaitingCharges.waitingMinutes(ARRIVED, ARRIVED.plusSeconds(1), 0)).isEqualTo(1);
    }

    @Test
    void aPartSecondOverAMinuteStartsTheNextMinute() {
        assertThat(WaitingCharges.waitingMinutes(ARRIVED, ARRIVED.plusMillis(60_400), 0)).isEqualTo(2);
        assertThat(WaitingCharges.waitingMinutes(ARRIVED, ARRIVED.plusMillis(180_001), 3)).isEqualTo(1);
        assertThat(WaitingCharges.waitingMinutes(ARRIVED, ARRIVED.plusMillis(60_000), 0)).isEqualTo(1);
    }

    @Test
    void unknownOrBackwardTimesWaitNothing() {
        assertThat(WaitingCharges.waitingMinutes(null, ARRIVED, 3)).isZero();
        assertThat(WaitingCharges.waitingMinutes(ARRIVED, null, 3)).isZero();
        assertThat(WaitingCharges.waitingMinutes(ARRIVED, ARRIVED.minusSeconds(60), 0)).isZero();
        assertThat(WaitingCharges.waitingMinutes(ARRIVED, ARRIVED.plusSeconds(600), -5)).isEqualTo(10);
    }

    @Test
    void chargeIsMinutesTimesRateHalfUpToTwoDecimals() {
        assertThat(WaitingCharges.charge(3, new BigDecimal("1.3333"))).isEqualByComparingTo("4.00");
        assertThat(WaitingCharges.charge(1, new BigDecimal("0.005"))).isEqualByComparingTo("0.01");
        assertThat(WaitingCharges.charge(0, new BigDecimal("2"))).isEqualByComparingTo("0.00");
        assertThat(WaitingCharges.charge(4, null)).isEqualByComparingTo("0.00");
        assertThat(WaitingCharges.charge(4, new BigDecimal("-1"))).isEqualByComparingTo("0.00");
        assertThat(WaitingCharges.charge(2, new BigDecimal("1.50")).scale()).isEqualTo(2);
    }

    @Test
    void rateSnapshotIsScaleFourAndNeverNegative() {
        assertThat(WaitingCharges.rateSnapshot(new BigDecimal("1.5"))).isEqualTo(new BigDecimal("1.5000"));
        assertThat(WaitingCharges.rateSnapshot(null)).isEqualTo(new BigDecimal("0.0000"));
        assertThat(WaitingCharges.rateSnapshot(new BigDecimal("-2"))).isEqualTo(new BigDecimal("0.0000"));
    }

    @Test
    void applyFoldsTheChargeIntoTheEstimateExactlyOnce() {
        RideRequestEntity ride = RideRequestEntity.builder().estimatedFare(new BigDecimal("180.00"))
                .arrivedAtPickupAt(ARRIVED).freeWaitingMinutes(3).waitingChargePerMin(new BigDecimal("2.0000")).build();

        WaitingCharges.apply(ride, ARRIVED.plusSeconds(7 * 60 + 10)); // 8 started minutes, 5 charged
        assertThat(ride.getWaitingMinutes()).isEqualTo(5);
        assertThat(ride.getWaitingCharge()).isEqualByComparingTo("10.00");
        assertThat(ride.getEstimatedFare()).isEqualByComparingTo("190.00");

        WaitingCharges.apply(ride, ARRIVED.plusSeconds(3600)); // a retried start changes nothing
        assertThat(ride.getWaitingMinutes()).isEqualTo(5);
        assertThat(ride.getEstimatedFare()).isEqualByComparingTo("190.00");
    }

    @Test
    void applyWithoutArrivalOrEstimateRecordsZeroOrKeepsNoEstimate() {
        RideRequestEntity notArrived = RideRequestEntity.builder().estimatedFare(new BigDecimal("50.00")).build();
        WaitingCharges.apply(notArrived, ARRIVED);
        assertThat(notArrived.getWaitingMinutes()).isZero();
        assertThat(notArrived.getWaitingCharge()).isEqualByComparingTo("0.00");
        assertThat(notArrived.getEstimatedFare()).isEqualByComparingTo("50.00");

        RideRequestEntity noEstimate = RideRequestEntity.builder().arrivedAtPickupAt(ARRIVED).freeWaitingMinutes(0)
                .waitingChargePerMin(BigDecimal.ONE).build();
        WaitingCharges.apply(noEstimate, ARRIVED.plusSeconds(120));
        assertThat(noEstimate.getWaitingCharge()).isEqualByComparingTo("2.00");
        assertThat(noEstimate.getEstimatedFare()).isNull();
    }

    @Test
    void resetClearsTheWait() {
        RideRequestEntity ride = RideRequestEntity.builder().arrivedAtPickupAt(ARRIVED).freeWaitingMinutes(3)
                .waitingChargePerMin(BigDecimal.ONE).waitingChargeStartedNotifiedAt(ARRIVED).build();
        WaitingCharges.reset(ride);
        assertThat(ride.getArrivedAtPickupAt()).isNull();
        assertThat(ride.getFreeWaitingMinutes()).isNull();
        assertThat(ride.getWaitingChargePerMin()).isNull();
        assertThat(ride.getWaitingChargeStartedNotifiedAt()).isNull();
    }
}
