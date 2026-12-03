package com.rider.dispatchservice.shared.constants;

/** Fixed money values of the dispatch service. */
public final class MoneyConstants {

    /** Currency an amount is read in when nothing else names one (fallback of {@code rider.dispatch.currency}). */
    public static final String DEFAULT_CURRENCY = "INR";

    /** Shape of a currency code (ISO 4217: three upper-case letters). */
    public static final String CURRENCY_CODE_REGEX = "[A-Z]{3}";

    private MoneyConstants() {
    }
}
