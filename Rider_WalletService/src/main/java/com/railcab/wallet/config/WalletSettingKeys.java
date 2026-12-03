package com.railcab.wallet.config;

/** Keys of the wallet's settings in Rider_ConfigService (config-definitions.json). */
public final class WalletSettingKeys {

    private WalletSettingKeys() {
    }

    /** Amounts at or above this need a second person's approval; 0 = off. */
    public static final String APPROVAL_THRESHOLD = "wallet.approvalThreshold";
}
