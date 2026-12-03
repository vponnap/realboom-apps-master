package com.railcab.searchsync.application.sync;

import com.railcab.searchsync.domain.error.FatalIndexException;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.RunOptions;
import com.railcab.searchsync.domain.job.SyncConstants;
import com.railcab.searchsync.domain.metrics.SyncMetrics;
import com.railcab.searchsync.domain.store.RejectedRecord;
import com.railcab.searchsync.domain.store.RejectedRecordStore;
import com.railcab.searchsync.domain.store.RejectionStage;
import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Everything one run of one job shares between its steps: identity, options, counters, the largest updated-at seen, and
 * the single place where a record is rejected (store row, counter, metric). One instance per run; the steps run in one
 * thread after another, the counters are atomic only for safety.
 */
public final class RunContext {

    private final String runId;
    private final JobSpec job;
    private final RunOptions options;
    private final Clock clock;
    private final SyncMetrics metrics;
    private final RejectedRecordStore rejectedStore;
    private final Instant startedAt;

    private final AtomicLong read = new AtomicLong();
    private final AtomicLong transformed = new AtomicLong();
    private final AtomicLong written = new AtomicLong();
    private final AtomicLong rejected = new AtomicLong();
    private final AtomicLong writeRejected = new AtomicLong();
    private final AtomicLong skipped = new AtomicLong();
    private final AtomicLong withoutOwner = new AtomicLong();
    private final AtomicReference<Instant> maxUpdated = new AtomicReference<>();
    private final AtomicReference<Instant> readFrom = new AtomicReference<>();

    public RunContext(String runId, JobSpec job, RunOptions options, Clock clock, SyncMetrics metrics,
                      RejectedRecordStore rejectedStore) {
        this.runId = runId;
        this.job = job;
        this.options = options;
        this.clock = clock;
        this.metrics = metrics;
        this.rejectedStore = rejectedStore;
        this.startedAt = clock.instant();
    }

    public String runId() {
        return runId;
    }

    public JobSpec job() {
        return job;
    }

    public RunOptions options() {
        return options;
    }

    public Clock clock() {
        return clock;
    }

    public SyncMetrics metrics() {
        return metrics;
    }

    public Instant startedAt() {
        return startedAt;
    }

    /** Counts a record read from the source and tracks the largest updated-at. */
    public void onRead(Instant updatedAt) {
        read.incrementAndGet();
        metrics.recordsRead(job.name(), job.model(), 1);
        if (updatedAt != null) {
            maxUpdated.accumulateAndGet(updatedAt, (a, b) -> a == null || b.isAfter(a) ? b : a);
        }
    }

    /** Counts a document built from a record. */
    public void onTransformed(boolean hasOwner) {
        transformed.incrementAndGet();
        metrics.recordsTransformed(job.name(), job.model(), 1);
        if (!hasOwner && job.ownership().carriesOwnerKey()) {
            withoutOwner.incrementAndGet();
            metrics.recordsWithoutOwner(job.name(), job.model(), 1);
        }
    }

    /** Counts documents acknowledged by the index. */
    public void onWritten(long count) {
        written.addAndGet(count);
        metrics.recordsWritten(job.name(), job.model(), count);
    }

    /** Counts a record Spring Batch skipped (it has already been rejected through {@link #reject}). */
    public void onSkipped() {
        skipped.incrementAndGet();
        metrics.recordsSkipped(job.name(), job.model(), 1);
    }

    /** Records a rejected record: stored with the run id, counted and metered. */
    public void reject(String key, String stage, String reason) {
        rejected.incrementAndGet();
        if (!RejectionStage.PROCESS.equals(stage)) {
            writeRejected.incrementAndGet();
        }
        metrics.recordsRejected(job.name(), job.model(), 1);
        String shortReason = reason == null ? ""
                : reason.length() > SyncConstants.MAX_REASON_LENGTH ? reason.substring(0, SyncConstants.MAX_REASON_LENGTH) : reason;
        rejectedStore.record(new RejectedRecord(runId, job.name(), job.model(), key, stage, shortReason, clock.instant()));
    }

    /** Like {@link #reject} for the write stages; fails the run once more than {@code skipLimit} were rejected there. */
    public void rejectOnWrite(String key, String stage, String reason, int skipLimit) {
        reject(key, stage, reason);
        if (writeRejected.get() > skipLimit) {
            throw new FatalIndexException(0, "more than " + skipLimit + " documents rejected while writing; last: " + reason, null);
        }
    }

    public long read() {
        return read.get();
    }

    public long transformed() {
        return transformed.get();
    }

    public long written() {
        return written.get();
    }

    public long rejected() {
        return rejected.get();
    }

    public long skipped() {
        return skipped.get();
    }

    public long withoutOwner() {
        return withoutOwner.get();
    }

    public Instant maxUpdated() {
        return maxUpdated.get();
    }

    /** The lower bound of updated-at this run reads from (INCREMENTAL / DATE_RANGE), set by the prepare step. */
    public Instant readFrom() {
        return readFrom.get();
    }

    public void readFrom(Instant from) {
        readFrom.set(from);
    }

    /** One line of counters for the log. */
    public String summary() {
        return "read=" + read.get() + " transformed=" + transformed.get() + " written=" + written.get() + " rejected="
                + rejected.get() + " skipped=" + skipped.get() + " withoutOwner=" + withoutOwner.get();
    }
}
