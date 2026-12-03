package com.rider.pricingservice.domain;

import java.math.BigDecimal;

/**
 * The currency written next to an amount (the {@code <column>_currency} columns of V8): set only where the amount is set, so
 * the two stay together as the tables' checks require.
 */
public final class AmountCurrency {

    private AmountCurrency() {
    }

    /** The currency of one amount: {@code currency} when the amount is set, otherwise none. */
    public static String of(BigDecimal amount, String currency) {
        return amount == null ? null : currency;
    }

    /** {@code preferred} when it is set, otherwise {@code fallback} (for example a row's stored currency, else the default). */
    public static String firstSet(String preferred, String fallback) {
        return preferred != null ? preferred : fallback;
    }
}
