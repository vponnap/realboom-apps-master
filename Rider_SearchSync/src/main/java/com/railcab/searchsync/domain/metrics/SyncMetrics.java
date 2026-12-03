package com.railcab.searchsync.domain.metrics;

import java.time.Duration;

/**
 * Port for run metrics. Tags are the low-cardinality job and model only; the implementation owns the metric names
 * ({@code searchsync.<area>.<name>}).
 */
public interface SyncMetrics {

    void recordsRead(String job, String model, long count);

    void recordsTransformed(String job, String model, long count);

    void recordsWritten(String job, String model, long count);

    void recordsRejected(String job, String model, long count);

    void recordsSkipped(String job, String model, long count);

    /** Documents written without an owner key although the job's ownership carries one. */
    void recordsWithoutOwner(String job, String model, long count);

    void bulkRetried(String job, String model, long retriedItems);

    void bulkSent(String job, String model, Duration latency, long bytes);

    void reconcileStale(String job, String model, long count);

    void reconcileDeleted(String job, String model, long count);

    void watermarkLag(String job, String model, Duration lag);

    void runFinished(String job, String model, String result, Duration duration);

    /** A metrics sink that records nothing (tests, dry tooling). */
    SyncMetrics NOOP = new SyncMetrics() {
        @Override
        public void recordsRead(String job, String model, long count) {
        }

        @Override
        public void recordsTransformed(String job, String model, long count) {
        }

        @Override
        public void recordsWritten(String job, String model, long count) {
        }

        @Override
        public void recordsRejected(String job, String model, long count) {
        }

        @Override
        public void recordsSkipped(String job, String model, long count) {
        }

        @Override
        public void recordsWithoutOwner(String job, String model, long count) {
        }

        @Override
        public void bulkRetried(String job, String model, long retriedItems) {
        }

        @Override
        public void bulkSent(String job, String model, Duration latency, long bytes) {
        }

        @Override
        public void reconcileStale(String job, String model, long count) {
        }

        @Override
        public void reconcileDeleted(String job, String model, long count) {
        }

        @Override
        public void watermarkLag(String job, String model, Duration lag) {
        }

        @Override
        public void runFinished(String job, String model, String result, Duration duration) {
        }
    };
}
