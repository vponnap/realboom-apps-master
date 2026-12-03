package com.rider.driverearningsservice.shared.constants;

/** Fixed money values shared by the payout and incentive features. */
public final class MoneyConstants {

    private MoneyConstants() {
    }

    /**
     * Currency recorded next to an amount when nothing else names one: the default of {@code rider.driver-earnings.currency}
     * (ISO 4217 code). A deployment with another currency sets the property, not this constant.
     */
    public static final String DEFAULT_CURRENCY = "INR";
}
