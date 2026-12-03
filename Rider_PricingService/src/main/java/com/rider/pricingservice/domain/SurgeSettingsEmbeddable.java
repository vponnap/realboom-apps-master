package com.rider.pricingservice.domain;

import jakarta.persistence.Embeddable;
import lombok.Data;

/** Surge thresholds embedded directly into fare_configs — see FareConfigEntity. */
@Embeddable
@Data
public class SurgeSettingsEmbeddable {
    private double maxSurgeMultiplier;
    private int triggerDriverCountBelow;
    private int triggerRideRequestsAbove;
}
