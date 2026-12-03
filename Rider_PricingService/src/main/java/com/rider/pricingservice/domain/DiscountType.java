package com.rider.pricingservice.domain;

/**
 * Closed set of promo-code discount types. The promo code stores the type as its {@link #name()} text
 * ({@code PromoCodeEntity#discountType}), so compare with {@code DiscountType.X.name().equals(value)}.
 */
public enum DiscountType {
    /** A fixed amount off the fare (also the default when no type is set). */
    FLAT,
    /** A percentage of the fare, optionally capped by the promo's maximum discount. */
    PERCENTAGE
}
