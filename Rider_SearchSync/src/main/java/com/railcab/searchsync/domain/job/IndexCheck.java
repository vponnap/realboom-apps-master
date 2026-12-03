package com.railcab.searchsync.domain.job;

/** Whether the engine verifies that the source has an index supporting range reads on the updated-at column. */
public enum IndexCheck {
    ENFORCE,
    SKIP
}
