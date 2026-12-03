package com.rider.onboardingservice.integration.provisioning;

/** Hides a secret value (a bank account number) inside text a downstream service sent back, before it is logged or shown. */
public final class SecretMasking {

    private SecretMasking() {
    }

    /**
     * @return {@code text} with every occurrence of {@code secret} replaced by {@link DriverProfileConstants#MASK};
     *         {@code text} unchanged when either is null or the secret is blank
     */
    public static String mask(String text, String secret) {
        if (text == null || secret == null || secret.isBlank()) {
            return text;
        }
        return text.replace(secret.strip(), DriverProfileConstants.MASK);
    }
}
