package com.rider.driverearningsservice.incentive.rule;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class IncentiveRulesTest {

    private final TripCountIncentiveRule tripCount = new TripCountIncentiveRule();
    private final HighRatingIncentiveRule highRating = new HighRatingIncentiveRule();
    private final ZeroCancellationIncentiveRule zeroCancellation = new ZeroCancellationIncentiveRule();

    private DriverIncentiveContext ctx(int trips, double rating, int streak) {
        return new DriverIncentiveContext("driver-1", trips, rating, streak, LocalDate.now());
    }

    @Test
    void tripCountBonusTiers() {
        assertThat(tripCount.isEligible(ctx(9, 4.0, 0))).isFalse();
        assertThat(tripCount.calculateBonus(ctx(9, 4.0, 0))).isEqualByComparingTo("0.00");
        assertThat(tripCount.calculateBonus(ctx(10, 4.0, 0))).isEqualByComparingTo("100.00");
        assertThat(tripCount.calculateBonus(ctx(20, 4.0, 0))).isEqualByComparingTo("250.00");
        assertThat(tripCount.calculateBonus(ctx(30, 4.0, 0))).isEqualByComparingTo("500.00");
    }

    @Test
    void highRatingThresholdAndBonus() {
        assertThat(highRating.isEligible(ctx(0, 4.79, 0))).isFalse();
        assertThat(highRating.isEligible(ctx(0, 4.8, 0))).isTrue();
        assertThat(highRating.calculateBonus(ctx(0, 4.8, 0))).isEqualByComparingTo("150.00");
    }

    @Test
    void zeroCancellationThresholdAndBonus() {
        assertThat(zeroCancellation.isEligible(ctx(0, 4.0, 19))).isFalse();
        assertThat(zeroCancellation.isEligible(ctx(0, 4.0, 20))).isTrue();
        assertThat(zeroCancellation.calculateBonus(ctx(0, 4.0, 20))).isEqualByComparingTo("200.00");
    }
}
