package com.railcab.franchise.adapter.in.scheduler;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

import com.railcab.franchise.application.DriverSubscriptionJobService;
import com.railcab.franchise.config.DriverSubscriptionProperties;

/** Each step of the subscription job runs even when an earlier one fails; the settings carry the configured values. */
class DriverSubscriptionJobTest {

    @Test
    void aFailingStepDoesNotStopTheOthers() {
        DriverSubscriptionJobService service = mock(DriverSubscriptionJobService.class);
        when(service.renewDue()).thenThrow(new IllegalStateException("db down"));
        when(service.creditDueCashback()).thenReturn(2);
        when(service.remindDue()).thenReturn(0);

        new DriverSubscriptionJob(service).run();

        verify(service).renewDue();
        verify(service).creditDueCashback();
        verify(service).remindDue();
    }

    @Test
    void thePropertiesBecomeTheSettings() {
        var settings = new DriverSubscriptionProperties(new BigDecimal("300"), Map.of("org-b", new BigDecimal("450")), Duration.ofHours(2),
                Duration.ofMinutes(30), 100, 120).toSettings(true);

        Assertions.assertThat(settings.duesLimit("org-a")).isEqualByComparingTo("300");
        Assertions.assertThat(settings.duesLimit("org-b")).isEqualByComparingTo("450");
        Assertions.assertThat(settings.lease()).isEqualTo(Duration.ofSeconds(120));
        Assertions.assertThat(settings.salesJournalEnabled()).isTrue();
    }
}
