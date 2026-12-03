package com.railcab.searchsync.domain.job;

import com.railcab.searchsync.domain.error.InvalidJobException;
import java.time.Duration;

/**
 * Every knob that bounds the work of a job. All values are validated on construction, so an out-of-range value is
 * rejected before any read or write.
 *
 * @param chunkSize      records per chunk (one transaction and one cursor commit)
 * @param fetchSize      rows requested from the source per round trip
 * @param maxBulkBytes   upper bound of one bulk request body
 * @param retryLimit     retries of a transient Elasticsearch failure
 * @param skipLimit      invalid records tolerated before the step fails
 * @param backoffInitial first retry delay (doubles per attempt, with jitter)
 * @param backoffMax     cap of the retry delay
 * @param countTolerance share of source documents that may be missing from the target at validation (0..1)
 */
public record Tuning(int chunkSize, int fetchSize, int maxBulkBytes, int retryLimit, int skipLimit,
                     Duration backoffInitial, Duration backoffMax, double countTolerance) {

    public Tuning {
        require(chunkSize, SyncConstants.MIN_CHUNK_SIZE, SyncConstants.MAX_CHUNK_SIZE, "tuning.chunk-size");
        require(fetchSize, SyncConstants.MIN_FETCH_SIZE, SyncConstants.MAX_FETCH_SIZE, "tuning.fetch-size");
        require(maxBulkBytes, SyncConstants.MIN_BULK_BYTES, SyncConstants.MAX_BULK_BYTES, "tuning.max-bulk-bytes");
        require(retryLimit, 0, SyncConstants.MAX_RETRY_LIMIT, "tuning.retry-limit");
        require(skipLimit, 0, SyncConstants.MAX_SKIP_LIMIT, "tuning.skip-limit");
        if (backoffInitial == null || backoffInitial.compareTo(SyncConstants.MIN_BACKOFF) < 0
                || backoffInitial.compareTo(SyncConstants.MAX_BACKOFF) > 0) {
            throw new InvalidJobException("tuning.backoff-initial must be between " + SyncConstants.MIN_BACKOFF
                    + " and " + SyncConstants.MAX_BACKOFF);
        }
        if (backoffMax == null || backoffMax.compareTo(backoffInitial) < 0
                || backoffMax.compareTo(SyncConstants.MAX_BACKOFF) > 0) {
            throw new InvalidJobException("tuning.backoff-max must be between backoff-initial and "
                    + SyncConstants.MAX_BACKOFF);
        }
        if (Double.isNaN(countTolerance) || countTolerance < 0 || countTolerance > 1) {
            throw new InvalidJobException("tuning.count-tolerance must be between 0 and 1");
        }
    }

    /** The defaults used when a job does not tune anything. */
    public static Tuning defaults() {
        return new Tuning(SyncConstants.DEFAULT_CHUNK_SIZE, SyncConstants.DEFAULT_FETCH_SIZE,
                SyncConstants.DEFAULT_BULK_BYTES, SyncConstants.DEFAULT_RETRY_LIMIT, SyncConstants.DEFAULT_SKIP_LIMIT,
                SyncConstants.DEFAULT_BACKOFF_INITIAL, SyncConstants.DEFAULT_BACKOFF_MAX,
                SyncConstants.DEFAULT_COUNT_TOLERANCE);
    }

    private static void require(int value, int min, int max, String name) {
        if (value < min || value > max) {
            throw new InvalidJobException(name + " must be between " + min + " and " + max + " but was " + value);
        }
    }
}
