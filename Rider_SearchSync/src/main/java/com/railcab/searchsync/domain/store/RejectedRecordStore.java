package com.railcab.searchsync.domain.store;

import java.time.Instant;

/** Port: the rejected-record store in the batch metadata database. Writes are committed independently of any chunk. */
public interface RejectedRecordStore {

    /** Stores a rejected record. */
    void record(RejectedRecord rejected);

    /** Number of records rejected in a run. */
    long countForRun(String runId);

    /** Deletes records older than the cutoff; returns how many. */
    int purgeOlderThan(Instant cutoff);
}
