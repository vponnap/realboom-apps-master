package com.matrimonial.api.service.config;

/** Fixed values of the platform settings documents (operational settings and security policy). */
public final class SettingsConstants {

    /** Id of the single settings document each settings collection holds. */
    public static final String SINGLETON_ID = "default";

    // Security policy defaults, used until an admin saves a policy.
    public static final int DEFAULT_SESSION_TIMEOUT_MINUTES = 30;
    public static final int DEFAULT_PASSWORD_ROTATION_DAYS = 90;

    private SettingsConstants() {
    }
}
