package com.rider.admin.shared.money;

/** Fixed money values shared by every AdminAPI feature that stores, reads or computes an amount. */
public final class MoneyConstants {

    private MoneyConstants() {
    }

    /**
     * Currency recorded next to an amount when nothing else names one, and the currency of an amount stored before
     * currencies were recorded: the default of {@code rider.admin.currency} (ISO 4217). A deployment with another currency
     * sets the property, not this constant.
     */
    public static final String DEFAULT_CURRENCY = "INR";

    /** Prefix of {@link MoneyProperties} ({@code rider.admin.currency}). */
    public static final String PROPERTY_PREFIX = "rider.admin";

    /** ISO 4217 code shape accepted for {@code rider.admin.currency}. */
    public static final String CURRENCY_CODE_PATTERN = "[A-Z]{3}";

    /** Decimal places of a computed amount (paise for INR), rounded half up. */
    public static final int AMOUNT_SCALE = 2;

    /** Name of the amount inside the wire object {@code { code, value }}. */
    public static final String VALUE_FIELD = "value";

    /** Decimal places of a dashboard total shown in whole currency units, rounded half up. */
    public static final int WHOLE_UNITS_SCALE = 0;
}
