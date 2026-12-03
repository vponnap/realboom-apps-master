package com.railcab.config.coverage.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Port for storing coverage runs; implemented by a JPA adapter (postgres) and a MongoDB adapter (mongo). */
public interface CoverageRunRepository {

    /** Inserts a run. */
    void save(CoverageRun run);

    /** A page of summaries (no documents), newest first: createdAt descending, then runId ascending. */
    List<CoverageRunSummary> findSummaries(int page, int size);

    /** Number of stored runs. */
    long count();

    /** One run with its document. */
    Optional<CoverageRun> findById(String runId);

    /** Ids of the {@code limit} newest runs in the same order as {@link #findSummaries}. */
    List<String> newestRunIds(int limit);

    /** Deletes the given runs; unknown ids are ignored (idempotent). Returns how many were removed. */
    int deleteByIds(Collection<String> runIds);
}
