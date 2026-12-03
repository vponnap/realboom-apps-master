package com.railcab.train.common.money;

import java.math.BigDecimal;

/**
 * Builds the {@link Money} the API returns from a stored or computed amount: in the amount's own currency (its stage-2
 * {@code _currency} column) when known, otherwise the deployment's ({@link MoneyDefaults#currency()}, published from
 * {@code railcab.train.currency}). A null amount stays null.
 */
public final class Amounts {

    private Amounts() {
    }

    /** An amount in the deployment's currency; null stays null. */
    public static Money of(BigDecimal value) {
        return Money.ofNullable(value, MoneyDefaults.currency());
    }

    /** An amount in {@code code}, or the deployment's currency when the code is unknown; null stays null. */
    public static Money of(BigDecimal value, String code) {
        return Money.ofNullable(value, code != null && !code.isBlank() ? code : MoneyDefaults.currency());
    }
}
