package com.railcab.reports.generation.metadata.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;

/**
 * Store-agnostic port for {@link ReportsMetadata} persistence. Implemented by
 * {@code ReportsMetadataMongoRepositoryAdapter} (default, using a single MongoDB
 * {@code findAndModify} for the atomic claim) or {@code ReportsMetadataJpaRepositoryAdapter} (a
 * portable fetch-candidate-then-conditional-update retry, mirroring the queue-entity adapters in
 * {@code generation.manual.queue.repository.jpa}), selected by
 * {@code railcab.reports.persistence.type} (mongo | jpa).
 *
 * <p>{@link #findRetryCandidates} compares {@code attemptCount < maxRetries} as an actual
 * field-to-field comparison. The original Mongo query
 * ({@code ReportRetryScheduler}) compared {@code attemptCount} against the literal string
 * {@code "maxRetries"} (a copy-paste bug -- BSON type ordering made it always true, so the retry
 * cap was never enforced). That bug has no representable equivalent in SQL (comparing an int
 * column to a string literal), so both adapters implement the evidently-intended comparison
 * instead of silently carrying the bug forward as unrepresentable dead logic.
 */
public interface ReportsMetadataRepository {

    ReportsMetadata save(ReportsMetadata metadata);

    ReportsMetadata update(ReportsMetadata metadata);

    Optional<ReportsMetadata> findById(String id);

    void requeueStaleInProgressJobs(Instant staleBefore);

    /**
     * Atomically claims the oldest claimable QUEUED job: scans the oldest candidates (sorted by
     * queuedAt, then id), skipping any that fail the same-report/format-limit business checks,
     * and atomically flips the first eligible one to IN_PROGRESS.
     */
    Optional<ReportsMetadata> claimNextQueuedJob(int scanLimit, ClaimEligibility eligibility);

    void requeueInProgressById(String id);

    boolean existsActiveInProgressByProductAndReportCode(String productName, String reportCode);

    long countInProgressByFormat(ReportFormatEnum format);

    List<ReportsMetadata> findRetryCandidates();

    /**
     * The jobs queued in [from, to) for the bound organization: what the dashboard statistics are counted from. Read from the
     * report service's own store (the source of truth), not from the search index, so the figures never lag a save.
     */
    List<ReportsMetadata> findQueuedBetween(Instant fromInclusive, Instant toExclusive);

    /** Callback used by {@link #claimNextQueuedJob} to apply the caller's business-rule checks per candidate. */
    interface ClaimEligibility {
        boolean isEligible(ReportsMetadata candidate);
    }
}
