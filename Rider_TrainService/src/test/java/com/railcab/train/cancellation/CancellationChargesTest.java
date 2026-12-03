package com.railcab.train.cancellation;

import com.railcab.train.cancellation.CancellationCharges.PassengerCharge;
import com.railcab.train.cancellation.CancellationCharges.Rule;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class CancellationChargesTest {

    private static final BigDecimal FARE = new BigDecimal("1000.00");

    @Test
    void over48HoursChargesFlatPlusGst() {
        PassengerCharge c = CancellationCharges.forPassenger("3A", false, false, FARE, Duration.ofHours(72));
        assertThat(c.rule()).isEqualTo(Rule.OVER_48_HOURS);
        assertThat(c.cancellationCharge()).isEqualByComparingTo("189.00"); // 180 + 5%
        assertThat(c.refundAmount()).isEqualByComparingTo("811.00");
    }

    @Test
    void between12And48HoursTakesLargerOfQuarterAndFlat() {
        PassengerCharge c = CancellationCharges.forPassenger("SL", false, false, FARE, Duration.ofHours(24));
        assertThat(c.rule()).isEqualTo(Rule.BETWEEN_12_AND_48_HOURS);
        assertThat(c.cancellationCharge()).isEqualByComparingTo("262.50"); // 250 + 5%
        PassengerCharge cheap = CancellationCharges.forPassenger("SL", false, false, new BigDecimal("100"), Duration.ofHours(24));
        assertThat(cheap.cancellationCharge()).isEqualByComparingTo("100.00"); // 126 capped at the fare
        assertThat(cheap.refundAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void between4And12HoursTakesLargerOfHalfAndFlat() {
        PassengerCharge c = CancellationCharges.forPassenger("3A", false, false, FARE, Duration.ofHours(6));
        assertThat(c.rule()).isEqualTo(Rule.BETWEEN_4_AND_12_HOURS);
        assertThat(c.cancellationCharge()).isEqualByComparingTo("525.00");
    }

    @Test
    void under4HoursNoRefund() {
        PassengerCharge c = CancellationCharges.forPassenger("3A", false, false, FARE, Duration.ofHours(2));
        assertThat(c.rule()).isEqualTo(Rule.UNDER_4_HOURS);
        assertThat(c.refundAmount()).isEqualByComparingTo("0.00");
        PassengerCharge departed = CancellationCharges.forPassenger("3A", false, false, FARE, Duration.ofHours(-1));
        assertThat(departed.refundAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void confirmedTatkalGetsNoRefundEvenFarAhead() {
        PassengerCharge c = CancellationCharges.forPassenger("3A", true, false, FARE, Duration.ofDays(10));
        assertThat(c.rule()).isEqualTo(Rule.TATKAL);
        assertThat(c.refundAmount()).isEqualByComparingTo("0.00");
        assertThat(c.cancellationCharge()).isEqualByComparingTo("1000.00");
    }

    @Test
    void waitlistedPaysFlatTwentyEvenForTatkal() {
        PassengerCharge c = CancellationCharges.forPassenger("3A", true, true, FARE, Duration.ofHours(1));
        assertThat(c.rule()).isEqualTo(Rule.WAITLISTED);
        assertThat(c.cancellationCharge()).isEqualByComparingTo("21.00");
    }

    @Test
    void unknownClassUsesDefaultFlat() {
        assertThat(CancellationCharges.flatCharge("XX")).isEqualByComparingTo("180");
        assertThat(CancellationCharges.flatCharge(null)).isEqualByComparingTo("180");
    }

    @Test
    void roundsHalfUpToTwoDecimals() {
        assertThat(CancellationCharges.withGst(new BigDecimal("33.30"))).isEqualByComparingTo("34.97"); // 33.30 + 1.67 (1.665)
        assertThat(CancellationCharges.money(new BigDecimal("1.005"))).isEqualByComparingTo("1.01");
    }

    @Test
    void nonRefundableSumsConvenienceAgentAndGatewayCharges() {
        BigDecimal n = CancellationCharges.nonRefundable(new BigDecimal("17.70"), new BigDecimal("0"),
                new BigDecimal("20"), new BigDecimal("10"), new BigDecimal("1.80"));
        assertThat(n).isEqualByComparingTo("49.50");
    }

    @Test
    void estimatedRefundUsesPaidAmountWhenPresentAndNeverGoesNegative() {
        assertThat(CancellationCharges.estimatedRefund(new BigDecimal("1100"), new BigDecimal("1000"),
                new BigDecimal("50"), new BigDecimal("189"))).isEqualByComparingTo("861.00");
        assertThat(CancellationCharges.estimatedRefund(null, new BigDecimal("1000"), BigDecimal.ZERO,
                new BigDecimal("189"))).isEqualByComparingTo("811.00");
        assertThat(CancellationCharges.estimatedRefund(new BigDecimal("100"), new BigDecimal("1000"),
                new BigDecimal("50"), new BigDecimal("189"))).isEqualByComparingTo("0.00");
    }

    @Test
    void chargesPercentIsZeroForZeroFare() {
        assertThat(CancellationCharges.chargesPercent(new BigDecimal("10"), BigDecimal.ZERO)).isEqualByComparingTo("0");
        assertThat(CancellationCharges.chargesPercent(new BigDecimal("189"), FARE)).isEqualByComparingTo("18.90");
    }
}
