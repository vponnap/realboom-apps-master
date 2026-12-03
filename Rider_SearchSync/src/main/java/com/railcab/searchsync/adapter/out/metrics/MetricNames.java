package com.railcab.searchsync.adapter.out.metrics;

/** Metric names and tag keys: {@code searchsync.<area>.<name>}. Low-cardinality tags only. */
public final class MetricNames {

    public static final String RECORDS_READ = "searchsync.records.read";
    public static final String RECORDS_TRANSFORMED = "searchsync.records.transformed";
    public static final String RECORDS_WRITTEN = "searchsync.records.written";
    public static final String RECORDS_REJECTED = "searchsync.records.rejected";
    public static final String RECORDS_SKIPPED = "searchsync.records.skipped";
    public static final String RECORDS_WITHOUT_OWNER = "searchsync.records.without_owner";
    public static final String BULK_RETRIED = "searchsync.bulk.retried";
    public static final String BULK_LATENCY = "searchsync.bulk.latency";
    public static final String BULK_BYTES = "searchsync.bulk.bytes";
    public static final String RECONCILE_STALE = "searchsync.reconcile.stale";
    public static final String RECONCILE_DELETED = "searchsync.reconcile.deleted";
    public static final String WATERMARK_LAG = "searchsync.watermark.lag";
    public static final String RUN_DURATION = "searchsync.run.duration";
    public static final String RUN_RESULT = "searchsync.run.result";

    public static final String TAG_JOB = "job";
    public static final String TAG_MODEL = "model";
    public static final String TAG_RESULT = "result";

    private MetricNames() {
    }
}
