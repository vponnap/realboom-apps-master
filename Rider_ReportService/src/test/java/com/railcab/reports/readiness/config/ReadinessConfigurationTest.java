package com.railcab.reports.readiness.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.railcab.reports.readiness.application.ReadinessSettings;
import com.railcab.reports.readiness.application.ReportsReadinessService;
import com.railcab.reports.readiness.domain.ReportsReadinessPort;

/** Validation of {@code railcab.reports.readiness.*} and the wiring built from it. */
class ReadinessConfigurationTest {

    @Test
    void buildsSettingsAndTheUseCase() {
        ReadinessConfiguration configuration = new ReadinessConfiguration();
        ReadinessSettings settings = configuration.readinessSettings(new ReadinessProperties(Duration.ofSeconds(2), 8, 32));
        assertThat(settings).isEqualTo(new ReadinessSettings(Duration.ofSeconds(2), 8, 32));
        try (ReportsReadinessService service = configuration.reportsReadinessService(mock(ReportsReadinessPort.class),
                Clock.systemUTC(), settings)) {
            assertThat(service).isNotNull();
        }
    }

    @Test
    void refusesAZeroOrNegativeBudget() {
        assertThatThrownBy(() -> new ReadinessProperties(Duration.ZERO, 8, 32))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("time-budget");
        assertThatThrownBy(() -> new ReadinessProperties(Duration.ofSeconds(-2), 8, 32))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
