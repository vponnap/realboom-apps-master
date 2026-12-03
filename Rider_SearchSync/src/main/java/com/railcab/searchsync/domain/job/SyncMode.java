package com.railcab.searchsync.domain.job;

/** What a run does. {@code --dry-run} is a separate, global flag that applies to every mode. */
public enum SyncMode {
    /** Upsert every source row into the live index. Creates the index when it is absent. */
    FULL,
    /** Upsert rows changed since the stored watermark (minus an overlap window). */
    INCREMENTAL,
    /** Upsert rows whose updated-at lies in an explicit, bounded {@code [from, to)} window. */
    DATE_RANGE,
    /** Find documents whose source row no longer exists and delete them (guarded). */
    RECONCILE,
    /** Compare a sample of source rows with what the live index holds. */
    PARITY;

    /** True for the modes that read the source and write documents. */
    public boolean writesDocuments() {
        return this == FULL || this == INCREMENTAL || this == DATE_RANGE;
    }

    /** True for the modes that filter the source on its updated-at column. */
    public boolean readsByUpdatedAt() {
        return this == INCREMENTAL || this == DATE_RANGE;
    }
}
