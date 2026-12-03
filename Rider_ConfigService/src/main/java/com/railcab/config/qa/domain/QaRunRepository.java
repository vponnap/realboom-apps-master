package com.railcab.config.qa.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Port for QA runs; implemented by a JPA adapter (postgres) and a MongoDB adapter (mongo). */
public interface QaRunRepository {

    /** Inserts the run, or replaces the stored run with the same id. */
    void save(QaRun run);

    /** The run uploaded for this build and workspace, if any (the idempotency key). */
    Optional<QaRunSummary> findByBuild(String environment, String jenkinsJob, int jenkinsBuildNumber, String workspace);

    /** Any run of this build, whatever its workspace (the other workspace of the same Jenkins build). */
    Optional<QaRunSummary> findAnyByBuild(String environment, String jenkinsJob, int jenkinsBuildNumber);

    /** A page of summaries (no scenarios): startedAt descending then id ascending. */
    List<QaRunSummary> findSummaries(QaRunFilter filter, int page, int size);

    /** Runs matching the filter. */
    long count(QaRunFilter filter);

    /** The newest runs matching the filter (no scenarios), at most {@code limit}: startedAt descending then id ascending. */
    List<QaRunSummary> findRecent(QaRunFilter filter, int limit);

    /** The newest runs of the given test sets (no scenarios), at most {@code limit}, newest first. */
    List<QaRunSummary> findRecentByTestSets(Collection<String> testSetIds, int limit);

    /** One run with its scenarios. */
    Optional<QaRun> findById(String id);
}
