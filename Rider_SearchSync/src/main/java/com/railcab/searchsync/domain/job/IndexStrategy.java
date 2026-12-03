package com.railcab.searchsync.domain.job;

/** How the target index is handled. */
public enum IndexStrategy {
    /** Upsert into the live index (never deletes it). */
    IN_PLACE,
    /** Zero-downtime rebuild into a new versioned index behind an alias. Not implemented; rejected at validation. */
    REBUILD_ALIAS
}
