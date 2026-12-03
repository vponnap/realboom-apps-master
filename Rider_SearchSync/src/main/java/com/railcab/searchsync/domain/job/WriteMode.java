package com.railcab.searchsync.domain.job;

/** How a document is written to Elasticsearch. */
public enum WriteMode {
    /** Replace the whole document by id; what Rider_SearchAPI does. */
    INDEX,
    /** Partial update with upsert: only the job's mapped slots change; other fields written by someone else stay. */
    MERGE
}
