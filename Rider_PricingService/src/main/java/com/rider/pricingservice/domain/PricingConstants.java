package com.rider.pricingservice.domain;

import java.math.BigDecimal;
import java.time.LocalTime;

/** Fixed pricing values shared by fare calculation, discounts and geo zones. */
public final class PricingConstants {

    /** Divisor turning a percentage into a fraction. */
    public static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /**
     * Start of the night-charge window (local convention: 22:00-06:00 is "night"). Fallback of the city-overridable
     * {@code pricing.nightStart} setting, used when live config is off or the value is missing or malformed.
     */
    public static final LocalTime NIGHT_START = LocalTime.of(22, 0);
    /** End of the night-charge window; fallback of {@code pricing.nightEnd}. */
    public static final LocalTime NIGHT_END = LocalTime.of(6, 0);

    /** Fewest points a geo-zone polygon may have. */
    public static final int MIN_POLYGON_POINTS = 3;

    /** Currency an amount is recorded in when nothing else names one (fallback of {@code rider.pricing.currency}). */
    public static final String DEFAULT_CURRENCY = "INR";

    /** Shape of a currency code (ISO 4217: three upper-case letters). */
    public static final String CURRENCY_CODE_REGEX = "[A-Z]{3}";

    /** Length of a stored currency code (the {@code <amount>_currency} columns of V8). */
    public static final int CURRENCY_CODE_LENGTH = 3;

    /** Scale of money amounts in fare breakdowns. */
    public static final int MONEY_SCALE = 2;

    /** Decimal places of a per-unit rate (per km, per minute, waiting per minute), as stored on the rate card. */
    public static final int RATE_SCALE = 4;

    /** Longest city code (matches {@code fare_configs.city_code} and the Config city master). */
    public static final int CITY_CODE_MAX_LENGTH = 20;

    /** Shape of a vehicle-type code, the same Config enforces on the catalogue (upper-case, digits and underscores, 2 to 30 characters). */
    public static final String VEHICLE_TYPE_CODE_REGEX = "[A-Z][A-Z0-9_]{1,29}";

    /** Separator of the vehicle-type list stored in {@code geo_zones.vehicle_types}. */
    public static final String VEHICLE_TYPES_SEPARATOR = ",";

    /** Lowest zone priority (the highest priority wins when zones overlap). */
    public static final int ZONE_PRIORITY_MIN = 0;
    /** Highest zone priority. */
    public static final int ZONE_PRIORITY_MAX = 1000;

    /** Largest fixed zone pickup or drop fee. */
    public static final BigDecimal ZONE_FEE_MAX = new BigDecimal("10000");

    /** Smallest manual zone surge multiplier (1.0 = no surge). */
    public static final BigDecimal ZONE_SURGE_MIN = BigDecimal.ONE;
    /** Largest manual zone surge multiplier. */
    public static final BigDecimal ZONE_SURGE_MAX = BigDecimal.TEN;
    /** Longest "set by" admin identifier stored with a zone surge ({@code geo_zones.surge_set_by}). */
    public static final int SURGE_SET_BY_MAX_LENGTH = 64;

    private PricingConstants() {
    }
}
