package com.railcab.train.common.money;

/** Fixed money values shared by the booking, cancellation, commission and dashboard features. */
public final class MoneyConstants {

    private MoneyConstants() {
    }

    /**
     * Currency recorded next to an amount when nothing else names one, and the currency of an amount stored before
     * currencies were recorded: the default of {@code railcab.train.currency} (ISO 4217 code). A deployment with another
     * currency sets the property, not this constant.
     */
    public static final String DEFAULT_CURRENCY = "INR";

    /** Length of an ISO 4217 currency code, the width of every {@code <amount>_currency} column. */
    public static final int CURRENCY_CODE_LENGTH = 3;

    /** ISO 4217 code shape accepted for {@code railcab.train.currency}. */
    public static final String CURRENCY_CODE_PATTERN = "[A-Z]{3}";
}
