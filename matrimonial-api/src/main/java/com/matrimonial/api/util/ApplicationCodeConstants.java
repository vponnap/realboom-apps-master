package com.matrimonial.api.util;

/**
 * The code this application has in the platform's fixed application catalogue (Rider_UAM, Access management, Applications).
 * It is the default for the UAM {@code apps} claim check ({@code app.security.uam.application-code}) and for the wallet app
 * code ({@code app.wallet.app-code}); both can still be overridden per deployment.
 */
public final class ApplicationCodeConstants {

    /** The matrimony application's catalogue code. */
    public static final String MATRIMONY_APPLICATION_CODE = "PASUPU_KUMKUMA_MATRIMONY_APP";

    private ApplicationCodeConstants() {
    }
}
