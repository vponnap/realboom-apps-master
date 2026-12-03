package com.matrimonial.api.util;

import java.math.BigDecimal;

/**
 * The currency stored next to an amount (the {@code <column>_currency} columns of V51 / PostgreSQL V17 and the
 * {@code <field>Currency} Mongo fields): set only where the amount is set, so the two stay together as the checks require, and
 * amounts read back without the trailing zeros the {@code numeric(19,4)} column adds.
 */
public final class AmountCurrency {

    private AmountCurrency() {
    }

    /**
     * The currency of a newly written amount.
     *
     * @param amount   the amount; may be null
     * @param currency the currency to record (the request's, or the deployment's)
     * @return {@code currency}, or null when the amount is not set
     */
    public static String of(BigDecimal amount, String currency) {
        return amount == null ? null : currency;
    }

    /**
     * The currency of an amount read back from storage: the stored one, or INR for a row or document written before currencies
     * were recorded; none when the amount is not set.
     *
     * @param stored the stored currency; null on an old document
     * @param amount the stored amount
     * @return the amount's currency
     */
    public static String stored(String stored, BigDecimal amount) {
        if (amount == null) {
            return null;
        }
        return stored != null ? stored : MoneyConstants.DEFAULT_CURRENCY;
    }

    /**
     * An amount as read back, without storage padding: 500000.0000 becomes 500000 and 12.5000 becomes 12.5, so the API keeps
     * showing the number the member entered.
     *
     * @param amount the stored amount; may be null
     * @return the same value with no trailing zeros (and never in exponent form), or null
     */
    public static BigDecimal plain(BigDecimal amount) {
        if (amount == null) {
            return null;
        }
        BigDecimal stripped = amount.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }
}
