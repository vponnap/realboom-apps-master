package com.railcab.train.reportjob;

import java.util.List;

/** Fixed values of the report job feature. Per-environment values live in {@link ReportJobProperties}. */
public final class ReportJobConstants {

    /** Scheduler lease name of the maintenance sweep. */
    public static final String LOCK_NAME = "train-report-jobs";
    /** Extra lease time on top of the sweep interval so the lease outlives one sweep. */
    public static final long LOCK_MARGIN_MS = 60_000L;

    /** Mongo collection of the jobs (also the name of their id sequence). */
    public static final String JOB_COLLECTION = "report_jobs";
    /** Mongo collection of the stored results. */
    public static final String RESULT_COLLECTION = "report_job_results";

    /**
     * Declared size of the result column (bytes). It only matters for the H2 schema the repository tests generate
     * (H2 caps VARBINARY at 1 MiB); PostgreSQL {@code bytea} is not length-limited. The real cap on a stored
     * result is {@link ReportJobProperties#maxResultBytes()}.
     */
    public static final int RESULT_COLUMN_LENGTH = 1_048_576;
    /** Longest stored failure reason. */
    public static final int MAX_FAILURE_REASON_LENGTH = 200;

    /** Failure reason for an unexpected error (details stay in the log). */
    public static final String GENERIC_FAILURE = "Report generation failed";
    /** Failure reason of a job whose worker disappeared (restart or crash). */
    public static final String INTERRUPTED_FAILURE = "Report generation was interrupted";
    /** Failure reason of an oversized result. */
    public static final String TOO_LARGE_FAILURE = "Report is too large; narrow the date range";

    /** CSV titles of the class distribution report (one row per class). */
    public static final List<String> CLASS_DISTRIBUTION_HEADERS =
            List.of("Class Code", "Class Name", "Bookings", "Revenue (INR)");

    /** Base of the downloaded file name. */
    public static final String FILE_NAME_PREFIX = "train-report";
    /** Grouping value for a per-day time series. */
    public static final String GROUPING_DAILY = "daily";
    /** Grouping value for a per-month time series (the default). */
    public static final String GROUPING_MONTHLY = "monthly";
    /** Request validation pattern of the date fields. */
    public static final String DATE_PATTERN = "^\\d{4}-\\d{2}-\\d{2}$";
    /** Request validation pattern of the grouping field. */
    public static final String GROUPING_PATTERN = "^(?i)(daily|monthly)$";
    /** Default page size of the job list. */
    public static final int DEFAULT_PAGE_SIZE = 20;

    private ReportJobConstants() {
    }

    /** How long the dispatcher waits for running report jobs on shutdown. */
    public static final long DISPATCHER_SHUTDOWN_WAIT_SECONDS = 10;
}
