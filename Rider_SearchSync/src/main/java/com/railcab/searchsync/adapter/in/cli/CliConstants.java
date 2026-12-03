package com.railcab.searchsync.adapter.in.cli;

/** Command-line option names. */
public final class CliConstants {

    public static final String OPT_JOB = "job";
    public static final String OPT_MODE = "mode";
    public static final String OPT_DRY_RUN = "dry-run";
    public static final String OPT_FROM = "from";
    public static final String OPT_TO = "to";
    public static final String OPT_TENANT = "tenant";
    public static final String OPT_CONFIRM = "confirm";
    public static final String OPT_RUN_KEY = "run-key";
    public static final String OPT_LIST_JOBS = "list-jobs";

    /** MDC keys of the log pattern. */
    public static final String MDC_RUN = "run";
    public static final String MDC_JOB = "job";

    private CliConstants() {
    }
}
