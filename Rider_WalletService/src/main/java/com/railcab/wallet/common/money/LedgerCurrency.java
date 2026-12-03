package com.railcab.wallet.common.money;

/**
 * The ledger currency of this deployment ({@code railcab.wallet.currency}), set once at startup by the configuration
 * ({@code MoneyConfiguration}). One deployment keeps one currency, so a single value serves every view and every legacy amount
 * read without a code. JSON (de)serializers are created by Jackson, not by Spring, which is why this is a holder and not a
 * bean. Until it is configured (plain unit tests) it is INR.
 */
public final class LedgerCurrency {

    private static volatile String code = MoneyConstants.DEFAULT_CURRENCY;

    private LedgerCurrency() {
    }

    /** @return the ledger currency (ISO 4217) */
    public static String code() {
        return code;
    }

    /** Sets the ledger currency; called by the configuration at startup. */
    public static void configure(String currency) {
        code = MoneyAmount.normalise(currency);
    }

    /** @return the amount in the ledger currency, rounded to its decimals; null for a null value */
    public static MoneyAmount amount(java.math.BigDecimal value) {
        return MoneyAmount.ofNullable(value, code);
    }
}
