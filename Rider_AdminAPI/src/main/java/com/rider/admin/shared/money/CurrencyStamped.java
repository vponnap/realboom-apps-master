package com.rider.admin.shared.money;

/**
 * A stored document that keeps a currency next to each of its amounts. The document stores (Mongo and Postgres jsonb) call
 * {@link #fillCurrencies(String)} right before saving, so every amount that is set leaves with a currency and every amount
 * that is not set leaves without one.
 */
public interface CurrencyStamped {

    /**
     * Sets the currency of each amount that has none yet to {@code currency} (an amount keeps the currency it already has),
     * and clears the currency of each amount that is not set.
     *
     * @param currency the deployment currency (ISO 4217)
     */
    void fillCurrencies(String currency);
}
