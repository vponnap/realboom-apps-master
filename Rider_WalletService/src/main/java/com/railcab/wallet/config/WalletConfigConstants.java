package com.railcab.wallet.config;

import java.time.Duration;

/** Fixed defaults of {@link WalletProperties} that are not worth an environment variable of their own. */
public final class WalletConfigConstants {

    private WalletConfigConstants() {
    }

    /** Default wait for an account row lock before a posting gives up with BUSY. */
    public static final Duration DEFAULT_LOCK_TIMEOUT = Duration.ofSeconds(5);

    /** Ledger currency when railcab.wallet.currency is not set (ISO 4217). */
    public static final String DEFAULT_CURRENCY = "INR";

    /** Shape of an ISO 4217 currency code. */
    public static final String CURRENCY_CODE_PATTERN = "[A-Z]{3}";
}
