package com.rider.pricingservice.config;

import com.railcab.configclient.ConfigClient;
import com.rider.pricingservice.domain.DropOutsideAreaPolicy;
import com.rider.pricingservice.domain.PricingConstants;
import com.rider.pricingservice.security.FareQuoteProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;

/**
 * The pricing settings read at run time. Each getter returns the live value from Rider_ConfigService when
 * live config is enabled ({@code rider.config.live.enabled=true}), and the value of the matching properties
 * class or built-in default ({@link PricingSettingKeys}) otherwise, which is also the fallback when Config is
 * unreachable. Behaviour is therefore unchanged until live config is switched on.
 *
 * <p>The city-aware getters take the city code (null = no city: the organization/global value) and the organization
 * (null = the current request's), so a city override set by one organization is only ever used for that organization.
 */
@Component
@Slf4j
public class PricingSettings {

    private final FareQuoteProperties fareQuote;
    private final ConfigClient configClient;

    @Autowired
    public PricingSettings(FareQuoteProperties fareQuote, ObjectProvider<ConfigClient> configClient) {
        this(fareQuote, configClient.getIfAvailable());
    }

    /** Settings backed by the properties alone, with no live config. */
    public PricingSettings(FareQuoteProperties fareQuote) {
        this(fareQuote, (ConfigClient) null);
    }

    /** Settings backed by {@code configClient} (null = properties and defaults only). */
    public PricingSettings(FareQuoteProperties fareQuote, ConfigClient configClient) {
        this.fareQuote = fareQuote;
        this.configClient = configClient;
    }

    /** How long a signed fare quote stays valid, in minutes. */
    public long fareQuoteTtlMinutes() {
        if (configClient == null) {
            return fareQuote.getTtlMinutes();
        }
        return configClient.getLong(PricingSettingKeys.FARE_QUOTE_TTL_MINUTES, fareQuote.getTtlMinutes());
    }

    /** Whether geo zones take part in fares for the city. */
    public boolean zonesEnabled(String cityCode, String tenantId) {
        if (configClient == null) {
            return PricingSettingKeys.DEFAULT_ZONES_ENABLED;
        }
        return configClient.getBoolean(PricingSettingKeys.ZONES_ENABLED, cityCode, tenantId,
                PricingSettingKeys.DEFAULT_ZONES_ENABLED);
    }

    /** Fee per km of the drop's distance outside the pickup city (never negative). */
    public BigDecimal outsideAreaPerKmFee(String cityCode, String tenantId) {
        return decimal(PricingSettingKeys.OUTSIDE_AREA_PER_KM_FEE, cityCode, tenantId,
                PricingSettingKeys.DEFAULT_OUTSIDE_AREA_PER_KM_FEE);
    }

    /** What happens to a drop outside the pickup city. */
    public DropOutsideAreaPolicy dropOutsideArea(String cityCode, String tenantId) {
        DropOutsideAreaPolicy fallback = DropOutsideAreaPolicy.parse(PricingSettingKeys.DEFAULT_DROP_OUTSIDE_AREA,
                DropOutsideAreaPolicy.ALLOW);
        if (configClient == null) {
            return fallback;
        }
        return DropOutsideAreaPolicy.parse(configClient.getString(PricingSettingKeys.DROP_OUTSIDE_AREA, cityCode,
                tenantId, PricingSettingKeys.DEFAULT_DROP_OUTSIDE_AREA), fallback);
    }

    /** Free pickup distance before the long-pickup fee; 0 = the fee is off. */
    public BigDecimal longPickupFreeKm(String cityCode, String tenantId) {
        return decimal(PricingSettingKeys.LONG_PICKUP_FREE_KM, cityCode, tenantId,
                PricingSettingKeys.DEFAULT_LONG_PICKUP_FREE_KM);
    }

    /** Long-pickup fee per km beyond the free distance. */
    public BigDecimal longPickupPerKmFee(String cityCode, String tenantId) {
        return decimal(PricingSettingKeys.LONG_PICKUP_PER_KM_FEE, cityCode, tenantId,
                PricingSettingKeys.DEFAULT_LONG_PICKUP_PER_KM_FEE);
    }

    /** Cap of the long-pickup fee; 0 = no cap. */
    public BigDecimal longPickupMaxFee(String cityCode, String tenantId) {
        return decimal(PricingSettingKeys.LONG_PICKUP_MAX_FEE, cityCode, tenantId,
                PricingSettingKeys.DEFAULT_LONG_PICKUP_MAX_FEE);
    }

    /** Start of the city's night window ({@link PricingConstants#NIGHT_START} when unset or malformed). */
    public LocalTime nightStart(String cityCode, String tenantId) {
        return time(PricingSettingKeys.NIGHT_START, cityCode, tenantId, PricingConstants.NIGHT_START);
    }

    /** End of the city's night window ({@link PricingConstants#NIGHT_END} when unset or malformed). */
    public LocalTime nightEnd(String cityCode, String tenantId) {
        return time(PricingSettingKeys.NIGHT_END, cityCode, tenantId, PricingConstants.NIGHT_END);
    }

    private BigDecimal decimal(String key, String cityCode, String tenantId, BigDecimal fallback) {
        if (configClient == null) {
            return fallback;
        }
        BigDecimal value = configClient.getDecimal(key, cityCode, tenantId, fallback);
        if (value == null || value.signum() < 0) {
            log.warn("Setting {} is negative or missing; using {}", key, fallback);
            return fallback;
        }
        return value;
    }

    private LocalTime time(String key, String cityCode, String tenantId, LocalTime fallback) {
        if (configClient == null) {
            return fallback;
        }
        String value = configClient.getString(key, cityCode, tenantId, fallback.toString());
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return LocalTime.parse(value.trim());
        } catch (DateTimeParseException e) {
            log.warn("Setting {} is not a HH:mm time; using {}", key, fallback);
            return fallback;
        }
    }
}
