package com.railcab.train.cancellation.persistence;

import com.railcab.train.common.money.AmountCurrency;

/**
 * Keeps every amount of a {@link TrainCancellation} next to its currency before the row is stored (the
 * {@code <column>_currency} columns of V9 and their checks): an amount keeps the currency it already has, a new amount
 * gets {@code currency}, and an amount that is not set has none. Called by both the JPA and the MongoDB adapter.
 */
public final class TrainCancellationCurrencies {

    private TrainCancellationCurrencies() {
    }

    /**
     * Sets the currency of the cancellation charges, the cash deducted and the refund amount.
     *
     * @param row      the row about to be stored
     * @param currency the currency for an amount that has none yet (ISO 4217)
     */
    public static void fill(TrainCancellation row, String currency) {
        row.setCancellationChargesCurrency(AmountCurrency.pick(row.getCancellationCharges(), row.getCancellationChargesCurrency(), currency));
        row.setCashDeductedCurrency(AmountCurrency.pick(row.getCashDeducted(), row.getCashDeductedCurrency(), currency));
        row.setRefundAmountCurrency(AmountCurrency.pick(row.getRefundAmount(), row.getRefundAmountCurrency(), currency));
    }
}
