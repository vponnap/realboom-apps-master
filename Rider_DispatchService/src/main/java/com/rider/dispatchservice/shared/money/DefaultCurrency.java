package com.rider.dispatchservice.shared.money;

/** Where the currency of an amount comes from when nothing else names one (the deployment's configured currency). */
public interface DefaultCurrency {

    /** The ISO 4217 code amounts are recorded in by default. */
    String currency();
}
