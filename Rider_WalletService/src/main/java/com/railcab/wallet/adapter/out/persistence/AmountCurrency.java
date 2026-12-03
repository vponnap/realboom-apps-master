package com.railcab.wallet.adapter.out.persistence;

import com.railcab.wallet.domain.model.Money;

import java.math.BigDecimal;

/**
 * The currency written next to an amount (the {@code <column>_currency} columns of V17): set only where the amount is set, so
 * the two stay together as the tables' checks require.
 */
public final class AmountCurrency {

    private AmountCurrency() {
    }

    /** @return {@code currency} when the amount is set, otherwise null */
    public static String of(BigDecimal amount, String currency) {
        return amount == null ? null : currency;
    }

    /** @return {@code currency} when the amount is set, otherwise null */
    public static String of(Money amount, String currency) {
        return amount == null ? null : currency;
    }
}
