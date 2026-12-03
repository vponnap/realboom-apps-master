package com.railcab.searchsync.domain.store;

import java.time.Instant;
import java.util.Optional;

/** Port: the per-job incremental watermark, kept in the batch metadata database. */
public interface WatermarkStore {

    /** The stored watermark of a job and tenant scope ({@code "*"} for all). */
    Optional<Instant> find(String job, String scope);

    /** Stores the watermark (insert or update). */
    void save(String job, String scope, Instant watermark, String runId);
}
