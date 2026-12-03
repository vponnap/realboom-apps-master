package com.rider.rideservice.client;

/** Wire constants for calls to Rider_PricingService. */
public final class PricingClientConstants {

    /** Internal fare estimate, relative to the pricing base URL. */
    public static final String ESTIMATE_PATH = "/internal/pricing/estimate";
    /** Internal check that a quoted fare is still valid. */
    public static final String QUOTE_VERIFY_PATH = "/internal/pricing/quote/verify";
    /** Internal long-pickup fee for an assigned driver's distance, relative to the pricing base URL. */
    public static final String LONG_PICKUP_FEE_PATH = "/internal/pricing/long-pickup-fee";
    /** Internal waiting charge per minute of a city and vehicle type, relative to the pricing base URL. */
    public static final String WAITING_RATE_PATH = "/internal/pricing/waiting-rate";
    public static final String PARAM_CITY_CODE = "cityCode";
    public static final String PARAM_VEHICLE_TYPE = "vehicleType";

    private PricingClientConstants() {
    }
}
