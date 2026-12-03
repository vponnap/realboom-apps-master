package com.rider.rideservice.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class SettlementBackoffTest {

    private static final Duration BASE = Duration.ofSeconds(30);
    private static final Duration MAX = Duration.ofMinutes(10);

    @Test
    void theFirstFailureWaitsTheBaseDelayAndEachFurtherOneDoublesIt() {
        assertThat(SettlementBackoff.delay(0, BASE, MAX)).isEqualTo(Duration.ofSeconds(30));
        assertThat(SettlementBackoff.delay(1, BASE, MAX)).isEqualTo(Duration.ofSeconds(60));
        assertThat(SettlementBackoff.delay(3, BASE, MAX)).isEqualTo(Duration.ofMinutes(4));
    }

    @Test
    void theDelayNeverPassesTheMaximumHoweverManyFailures() {
        assertThat(SettlementBackoff.delay(5, BASE, MAX)).isEqualTo(MAX);
        assertThat(SettlementBackoff.delay(Integer.MAX_VALUE, BASE, MAX)).isEqualTo(MAX);
    }

    @Test
    void aNegativeCountIsTreatedAsNoFailures() {
        assertThat(SettlementBackoff.delay(-1, BASE, MAX)).isEqualTo(BASE);
    }
}
