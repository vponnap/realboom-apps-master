package com.railcab.searchsync.support;

import com.railcab.searchsync.application.sync.RunContext;
import com.railcab.searchsync.domain.job.FieldMapping;
import com.railcab.searchsync.domain.job.IndexCheck;
import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.JobTarget;
import com.railcab.searchsync.domain.job.Ownership;
import com.railcab.searchsync.domain.job.RunOptions;
import com.railcab.searchsync.domain.job.SourceSpec;
import com.railcab.searchsync.domain.job.SyncMode;
import com.railcab.searchsync.domain.job.Transform;
import com.railcab.searchsync.domain.job.Tuning;
import com.railcab.searchsync.domain.job.WriteMode;
import com.railcab.searchsync.domain.metrics.SyncMetrics;
import com.railcab.searchsync.domain.store.RejectedRecordStore;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

/** Builders of small job definitions for tests. */
public final class TestJobs {

    public static final Instant NOW = Instant.parse("2026-07-01T10:00:00Z");
    public static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    public static final String INDEX = "railcab-search";

    private TestJobs() {
    }

    /** A USER-like job over the in-memory source: key id, tenant column tenant, updated column changed. */
    public static JobSpec users(Tuning tuning) {
        return new JobSpec("users", "USER", Ownership.TENANT, WriteMode.INDEX,
                new SourceSpec("memory", "mem", "users", null, List.of(), null, "id", "tenant", "changed", IndexCheck.ENFORCE, null, null),
                List.of(FieldMapping.copy("text1", "name"), FieldMapping.of("text2", Transform.LOWERCASE, "email")),
                new JobTarget(INDEX, null), tuning);
    }

    /** The same with default tuning. */
    public static JobSpec users() {
        return users(Tuning.defaults());
    }

    /** Tuning with a small bulk limit and quick retries. */
    public static Tuning tuning(int chunk, int maxBulkBytes, int retries, int skipLimit) {
        return new Tuning(chunk, 100, maxBulkBytes, retries, skipLimit, Duration.ofMillis(50), Duration.ofMillis(200), 0.0);
    }

    /** A run context with in-memory stores. */
    public static RunContext run(JobSpec job, RunOptions options, RejectedRecordStore rejected) {
        return new RunContext("run00001", job, options, CLOCK, SyncMetrics.NOOP, rejected);
    }

    /** Options of a mode. */
    public static RunOptions options(SyncMode mode) {
        return RunOptions.of(mode, "key");
    }
}
