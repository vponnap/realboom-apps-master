package com.matrimonial.api.util;

/** Fixed money values shared by the features that store an amount with its currency. */
public final class MoneyConstants {

    private MoneyConstants() {
    }

    /**
     * Currency recorded next to an amount when nothing else names one, and the currency of an amount stored before currencies
     * were recorded: the default of {@code matrimonial.currency} (ISO 4217). A deployment with another currency sets the
     * property, not this constant.
     */
    public static final String DEFAULT_CURRENCY = "INR";

    /** Prefix of {@link com.matrimonial.api.config.MoneyProperties} ({@code matrimonial.currency}). */
    public static final String PROPERTY_PREFIX = "matrimonial";

    /** ISO 4217 code shape accepted for {@code matrimonial.currency}. */
    public static final String CURRENCY_CODE_PATTERN = "[A-Z]{3}";

    /** Decimal places of an amount in a currency without a fixed number of them (such as XAU). */
    public static final int AMOUNT_SCALE = 2;
}
