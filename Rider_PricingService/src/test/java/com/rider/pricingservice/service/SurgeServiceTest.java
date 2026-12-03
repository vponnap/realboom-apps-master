package com.rider.pricingservice.service;

import com.rider.pricingservice.domain.SurgeSettingsEmbeddable;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SurgeServiceTest {

    private final SurgeService service = new SurgeService();

    private static SurgeSettingsEmbeddable settings(double max, int driversBelow, int requestsAbove) {
        SurgeSettingsEmbeddable s = new SurgeSettingsEmbeddable();
        s.setMaxSurgeMultiplier(max);
        s.setTriggerDriverCountBelow(driversBelow);
        s.setTriggerRideRequestsAbove(requestsAbove);
        return s;
    }

    @Test
    void noSettingsOrUnconfiguredSurgeIsNeutral() {
        assertThat(service.computeMultiplier(null, 1, 100)).isEqualTo(1.0);
        assertThat(service.computeMultiplier(settings(1.0, 5, 5), 1, 100)).isEqualTo(1.0);
    }

    @Test
    void missingSignalsAreNeutral() {
        assertThat(service.computeMultiplier(settings(2.0, 5, 5), null, 10)).isEqualTo(1.0);
        assertThat(service.computeMultiplier(settings(2.0, 5, 5), 1, null)).isEqualTo(1.0);
    }

    @Test
    void balancedMarketIsNeutral() {
        assertThat(service.computeMultiplier(settings(2.0, 5, 10), 10, 3)).isEqualTo(1.0);
    }

    @Test
    void highDemandScalesLinearlyAndIsCapped() {
        // low supply (1 < 5 drivers) activates surge; 5 pending / 10 trigger = 0.5 -> 1 + (2-1)*0.5
        assertThat(service.computeMultiplier(settings(2.0, 5, 10), 1, 5)).isEqualTo(1.5);
        // demand far above the trigger caps at max
        assertThat(service.computeMultiplier(settings(2.0, 5, 10), 10, 500)).isEqualTo(2.0);
    }

    @Test
    void lowSupplyWithZeroDemandTriggerUsesFullRatio() {
        assertThat(service.computeMultiplier(settings(1.8, 5, 0), 1, 0)).isEqualTo(1.8);
    }
}
