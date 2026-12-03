package com.railcab.train.commission.persistence;

import com.railcab.train.common.money.AmountCurrency;
import java.util.Locale;

/**
 * Keeps a class commission's value next to its currency before the row is stored (V9): the value is a percentage when
 * the commission type is {@code percentage} (no currency) and a flat amount otherwise (with a currency). Called by both
 * the JPA and the MongoDB adapter, and by the MongoDB mapper for documents written before the currency existed.
 */
public final class TrainClassCommissionCurrencies {

    /** The commission type whose value is a percentage, not an amount. */
    public static final String PERCENTAGE_TYPE = "percentage";

    private TrainClassCommissionCurrencies() {
    }

    /**
     * Sets the currency of the commission value: none for a percentage, otherwise the currency it already has or
     * {@code currency}.
     *
     * @param row      the row about to be stored (or just read)
     * @param currency the currency for a flat value that has none yet (ISO 4217)
     */
    public static void fill(TrainClassCommission row, String currency) {
        row.setCommissionValueCurrency(isPercentage(row.getCommissionType()) ? null
                : AmountCurrency.pick(row.getCommissionValue(), row.getCommissionValueCurrency(), currency));
    }

    /** @return true when the type makes the value a percentage */
    public static boolean isPercentage(String commissionType) {
        return commissionType != null && PERCENTAGE_TYPE.equals(commissionType.toLowerCase(Locale.ROOT));
    }
}
