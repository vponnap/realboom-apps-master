package com.railcab.franchise.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import com.railcab.franchise.domain.commission.CommissionTierSettings;
import com.railcab.franchise.domain.commission.PlaceTypeTierMode;

import jakarta.validation.constraints.NotNull;

/**
 * The place-type tier of commission plans ({@code franchise.commission.place-type-tier.*}).
 *
 * @param mode OFF (tier ignored), SHADOW (tier looked up and logged next to the applied plan, which does not change; the default)
 *             or ON (the tier takes part in finding the plan)
 */
@Validated
@ConfigurationProperties(prefix = "franchise.commission.place-type-tier")
public record CommissionPlaceTypeTierProperties(@DefaultValue("SHADOW") @NotNull PlaceTypeTierMode mode) {

    public CommissionTierSettings toSettings() {
        return new CommissionTierSettings(mode);
    }
}
