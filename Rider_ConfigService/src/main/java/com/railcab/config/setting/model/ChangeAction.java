package com.railcab.config.setting.model;

/** What a history row records. */
public enum ChangeAction {
    /** A value was set. */
    SET,
    /** An override was removed. */
    REMOVE,
    /** A value was restored from history. */
    ROLLBACK,
    /** A scheduled change became effective. */
    SCHEDULED_ACTIVATED,
    /** The catalog default was stored as the first global value (first-run seeding). */
    SEED
}
