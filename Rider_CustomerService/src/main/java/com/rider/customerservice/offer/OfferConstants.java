package com.rider.customerservice.offer;

import com.rider.customerservice.shared.constants.ApiPathConstants;

/** Fixed values of the promo-offer feature. */
public final class OfferConstants {

    private OfferConstants() {
    }

    /** Base path of the offers API. */
    public static final String OFFERS_PATH = ApiPathConstants.CUSTOMER_API_BASE + "/offers";
    /** Uses per customer assumed when a promo code does not set its own per-user limit. */
    public static final int DEFAULT_PER_USER_LIMIT = 1;
}
