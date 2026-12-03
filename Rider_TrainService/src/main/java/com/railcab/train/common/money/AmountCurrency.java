package com.railcab.train.common.money;

import java.math.BigDecimal;

/**
 * The currency stored next to an amount (the {@code <column>_currency} columns of V9): set only where the amount is set,
 * so the two stay together as the tables' checks require.
 */
public final class AmountCurrency {

    private AmountCurrency() {
    }

    /**
     * The currency to store for one amount: none when the amount is not set, otherwise the currency it already has, or
     * {@code currency} when it has none yet.
     *
     * @param amount   the amount
     * @param existing the currency the amount already carries; may be null
     * @param currency the currency for an amount that has none yet
     * @return the currency to store, null exactly when the amount is null
     */
    public static String pick(BigDecimal amount, String existing, String currency) {
        if (amount == null) {
            return null;
        }
        return existing != null ? existing : currency;
    }

    /**
     * The currency of an amount read back from a stored document: the stored currency, or INR for a document written
     * before currencies were recorded; none when the amount is not set.
     *
     * @param stored the stored currency; null on an old document
     * @param amount the stored amount
     * @return the amount's currency
     */
    public static String stored(String stored, BigDecimal amount) {
        return pick(amount, stored, MoneyConstants.DEFAULT_CURRENCY);
    }
}
