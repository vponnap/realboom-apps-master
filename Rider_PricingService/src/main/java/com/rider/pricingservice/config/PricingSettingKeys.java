package com.rider.pricingservice.config;

import java.math.BigDecimal;

/**
 * Keys of the pricing settings in Rider_ConfigService's catalogue ({@code config-definitions.json}) and the built-in
 * defaults used when live config is off or Config cannot answer. The names are queryable history there; never rename
 * them. Every default equals the catalogue {@code defaultValue}.
 */
public final class PricingSettingKeys {

    public static final String FARE_QUOTE_TTL_MINUTES = "pricing.fareQuoteTtlMinutes";

    /** Start of the night-charge window, "HH:mm" in the city's time zone (city-overridable). */
    public static final String NIGHT_START = "pricing.nightStart";
    /** End of the night-charge window, "HH:mm" (city-overridable). */
    public static final String NIGHT_END = "pricing.nightEnd";
    /** Whether geo zones take part in fares (city-overridable). */
    public static final String ZONES_ENABLED = "pricing.zones.enabled";
    /** Fee per km of the drop's distance outside the pickup city, with {@link #DROP_OUTSIDE_AREA} ALLOW_WITH_FEE. */
    public static final String OUTSIDE_AREA_PER_KM_FEE = "pricing.outsideArea.perKmFee";
    /** Free pickup distance before the long-pickup fee applies; 0 = fee off. */
    public static final String LONG_PICKUP_FREE_KM = "pricing.longPickup.freeKm";
    /** Long-pickup fee per km beyond the free distance. */
    public static final String LONG_PICKUP_PER_KM_FEE = "pricing.longPickup.perKmFee";
    /** Cap of the long-pickup fee; 0 = no cap. */
    public static final String LONG_PICKUP_MAX_FEE = "pricing.longPickup.maxFee";
    /** ALLOW, ALLOW_WITH_FEE or BLOCK (owner rider-ride, read here for the fee). */
    public static final String DROP_OUTSIDE_AREA = "ride.dropOutsideArea";

    /** Catalogue default of {@link #ZONES_ENABLED}. */
    public static final boolean DEFAULT_ZONES_ENABLED = false;
    /** Catalogue default of {@link #OUTSIDE_AREA_PER_KM_FEE}. */
    public static final BigDecimal DEFAULT_OUTSIDE_AREA_PER_KM_FEE = BigDecimal.ZERO;
    /** Catalogue default of {@link #LONG_PICKUP_FREE_KM} (off). */
    public static final BigDecimal DEFAULT_LONG_PICKUP_FREE_KM = BigDecimal.ZERO;
    /** Catalogue default of {@link #LONG_PICKUP_PER_KM_FEE}. */
    public static final BigDecimal DEFAULT_LONG_PICKUP_PER_KM_FEE = BigDecimal.ZERO;
    /** Catalogue default of {@link #LONG_PICKUP_MAX_FEE} (no cap). */
    public static final BigDecimal DEFAULT_LONG_PICKUP_MAX_FEE = BigDecimal.ZERO;
    /** Catalogue default of {@link #DROP_OUTSIDE_AREA}. */
    public static final String DEFAULT_DROP_OUTSIDE_AREA = "ALLOW";

    private PricingSettingKeys() {
    }
}
