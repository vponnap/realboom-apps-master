package com.railcab.searchsync.domain.job;

import java.time.Duration;

/**
 * Process-wide settings that are not per job.
 *
 * @param indexName             default target index
 * @param overlap               incremental overlap window
 * @param maxDateRangeSpan      longest allowed DATE_RANGE window
 * @param maxDeletions          reconcile: most documents one run may delete
 * @param maxDeletionRatio      reconcile: most documents (share of those scanned) one run may delete
 * @param paritySampleSize      parity: rows sampled
 * @param parityTolerance       parity: share of sampled rows allowed to differ
 * @param rejectedRetentionDays days the rejected-record rows are kept
 * @param indexShards           shards for an index this tool creates (below 0 = Elasticsearch default)
 * @param indexReplicas         replicas for an index this tool creates (below 0 = Elasticsearch default)
 */
public record SyncSettings(String indexName, Duration overlap, Duration maxDateRangeSpan, int maxDeletions,
                           double maxDeletionRatio, int paritySampleSize, double parityTolerance,
                           int rejectedRetentionDays, int indexShards, int indexReplicas) {

    /** Defaults for tests and for a process with no overrides. */
    public static SyncSettings defaults(String indexName) {
        return new SyncSettings(indexName, SyncConstants.DEFAULT_OVERLAP, SyncConstants.DEFAULT_DATE_RANGE_SPAN,
                SyncConstants.DEFAULT_RECONCILE_DELETIONS, SyncConstants.DEFAULT_RECONCILE_RATIO,
                SyncConstants.DEFAULT_PARITY_SAMPLE, 0.0, SyncConstants.DEFAULT_REJECTED_RETENTION_DAYS, -1, -1);
    }
}
