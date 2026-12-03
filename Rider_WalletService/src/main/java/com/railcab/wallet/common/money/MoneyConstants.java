package com.railcab.wallet.common.money;

/** Fixed values of the wire money shape. */
public final class MoneyConstants {

    private MoneyConstants() {
    }

    /** JSON field of the currency code. */
    public static final String FIELD_CODE = "code";
    /** JSON field of the amount. */
    public static final String FIELD_VALUE = "value";
    /** Decimals used for a currency that has no fixed number of decimals. */
    public static final int FALLBACK_DECIMALS = 2;
    /** Currency of the ledger until the configuration sets it (railcab.wallet.currency). */
    public static final String DEFAULT_CURRENCY = "INR";
    /** Answer when an amount is neither {code, value}, a number nor a decimal string. */
    public static final String NOT_AN_AMOUNT = "An amount is {\"code\": \"INR\", \"value\": 10.00} or a number";
}
