package com.rider.customerservice.shared.constants;

/** Fixed values of the amounts this service stores. */
public final class MoneyConstants {

    private MoneyConstants() {
    }

    /** Currency of an amount when neither the request nor a related row names one, unless {@code rider.currency} says otherwise. */
    public static final String DEFAULT_CURRENCY = "INR";
}
