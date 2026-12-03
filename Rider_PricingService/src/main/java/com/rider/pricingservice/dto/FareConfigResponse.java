package com.rider.pricingservice.dto;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.Map;

@Data
@Builder
public class FareConfigResponse {
    private String id;
    private boolean active;
    private Instant effectiveFrom;
    /** Set only for configs created via the internal admin API; null otherwise. */
    private String createdBy;
    /** City the card is for; null = the organization's default card. */
    private String cityCode;
    private Map<String, FareConfigRequest.VehicleRateDto> vehicleRates;
    private FareConfigRequest.SurgeSettingsDto surgeSettings;
}
