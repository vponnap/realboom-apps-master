package com.rider.customerservice.shared.money;

import java.math.BigDecimal;

/**
 * The currency written next to an amount (the {@code <column>_currency} columns of V9): set only where the amount is set, so
 * the two stay together as the tables' checks require.
 */
public final class AmountCurrency {

    private AmountCurrency() {
    }

    /** The currency of one amount: {@code currency} when the amount is set, otherwise none. */
    public static String of(BigDecimal amount, String currency) {
        return amount == null ? null : currency;
    }
}
