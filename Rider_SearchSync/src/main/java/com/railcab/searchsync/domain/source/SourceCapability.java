package com.railcab.searchsync.domain.source;

/** Optional abilities of a source type; the planner refuses a mode whose capability the source lacks. */
public enum SourceCapability {
    /** Can answer "which of these keys still exist" (needed by RECONCILE). */
    KEY_LOOKUP,
    /** Can verify an index supporting updated-at range reads (needed by INCREMENTAL / DATE_RANGE with ENFORCE). */
    INDEX_CHECK,
    /** Can order and filter by the updated-at field (needed by INCREMENTAL / DATE_RANGE). */
    UPDATED_AT_READ
}
