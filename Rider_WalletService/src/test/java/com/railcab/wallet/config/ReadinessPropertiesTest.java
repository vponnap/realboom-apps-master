package com.railcab.wallet.config;

import com.railcab.wallet.application.readiness.ReadinessSettings;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Defaults and validation of {@code railcab.wallet.readiness.*}, and the settings built from them. */
class ReadinessPropertiesTest {

    @Test
    void defaultsToATwoSecondBudgetAndABoundedPool() {
        ReadinessProperties p = new ReadinessProperties(null, null, null);
        assertThat(p.timeBudget()).isEqualTo(Duration.ofSeconds(2));
        assertThat(p.maxConcurrency()).isEqualTo(8);
        assertThat(p.queueCapacity()).isEqualTo(32);
        ReadinessSettings settings = new ReadinessConfiguration().readinessSettings(p);
        assertThat(settings).isEqualTo(new ReadinessSettings(Duration.ofSeconds(2), 8, 32));
    }

    @Test
    void keepsConfiguredValues() {
        ReadinessProperties p = new ReadinessProperties(Duration.ofMillis(1500), 2, 4);
        assertThat(p.timeBudget()).isEqualTo(Duration.ofMillis(1500));
        assertThat(p.maxConcurrency()).isEqualTo(2);
        assertThat(p.queueCapacity()).isEqualTo(4);
    }

    @Test
    void refusesAZeroOrNegativeBudget() {
        assertThatThrownBy(() -> new ReadinessProperties(Duration.ZERO, null, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("time-budget");
        assertThatThrownBy(() -> new ReadinessProperties(Duration.ofSeconds(-1), null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
