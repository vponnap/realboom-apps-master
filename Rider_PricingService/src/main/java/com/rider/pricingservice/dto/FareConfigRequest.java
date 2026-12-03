package com.rider.pricingservice.dto;


import com.rider.pricingservice.shared.money.Money;
import java.math.BigDecimal;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Map;

@Data
public class FareConfigRequest {

    /** Keyed by VehicleType name (e.g. "BIKE", "CAB_ECONOMY"). */
    @NotEmpty
    private Map<String, VehicleRateDto> vehicleRates;

    private SurgeSettingsDto surgeSettings;

    /**
     * City the card is for (upper-cased on save); null or blank = the organization's default card. One card is
     * active per (organization, city).
     */
    @Size(max = 20, message = "cityCode must be at most 20 characters")
    private String cityCode;

    /** Whether this config should be activated immediately on creation. Defaults to false. */
    private boolean active;

    @Data
    public static class VehicleRateDto {
        /** Flat amount {code, value}; the per-unit rates below stay plain numbers (money per km / per minute). */
        private Money baseFare;
        private BigDecimal perKmRate;
        private BigDecimal perMinuteRate;
        private Money minimumFare;
        private double nightChargePct;
        private BigDecimal waitingChargePerMin;
    }

    @Data
    public static class SurgeSettingsDto {
        private double maxSurgeMultiplier;
        private int triggerDriverCountBelow;
        private int triggerRideRequestsAbove;
    }
}
