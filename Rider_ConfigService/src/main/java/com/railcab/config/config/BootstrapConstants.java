package com.railcab.config.config;

import java.util.Set;

/** Fixed values used by the startup checks in this package. */
public final class BootstrapConstants {

    private BootstrapConstants() {
    }

    /** Profiles that make "maker-checker off" acceptable (at least one must be active). */
    public static final Set<String> LOCAL_PROFILES = Set.of("local", "dev", "test");

    /** Infrastructure profiles that do not change the environment's nature. */
    public static final Set<String> NEUTRAL_PROFILES = Set.of("postgres", "mongo", "vault");
}
