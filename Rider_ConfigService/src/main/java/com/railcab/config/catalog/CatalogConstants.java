package com.railcab.config.catalog;

/** Fixed values used when loading the catalog and seeding its defaults. */
public final class CatalogConstants {

    private CatalogConstants() {
    }

    /** Actor recorded for seeded values. */
    public static final String SYSTEM = "system";

    /** Reason recorded for seeded values. */
    public static final String REASON = "initial default";

    /** Definitions seeded per transaction batch. */
    public static final int SEED_BATCH = 25;
}
