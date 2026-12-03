package com.railcab.searchsync.application.plan;

import com.railcab.searchsync.domain.job.JobSpec;
import com.railcab.searchsync.domain.job.RunOptions;
import com.railcab.searchsync.domain.source.SourceReaderFactory;

/**
 * A validated job and run options, ready to be built into a batch job.
 *
 * @param job     the job
 * @param options the run options
 * @param source  the source factory of the job
 */
public record Plan(JobSpec job, RunOptions options, SourceReaderFactory source) {

    /** The scope key under which this run's watermark is stored. */
    public String watermarkScope() {
        return options.tenant() == null ? WATERMARK_ALL : options.tenant();
    }

    /** Scope of a watermark that covers every tenant. */
    public static final String WATERMARK_ALL = "*";
}
