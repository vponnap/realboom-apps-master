package com.railcab.searchsync.adapter.in.batch;

/** Names used by the batch job assembly: job name prefix, step names, execution-context keys, parameters. */
public final class BatchConstants {

    public static final String JOB_PREFIX = "searchsync.";

    public static final String STEP_PREPARE = "prepareTarget";
    public static final String STEP_READ_ARCHIVE = "readArchive";
    public static final String STEP_READ_ACTIVE = "readActive";
    public static final String STEP_VALIDATE = "validate";
    public static final String STEP_RECONCILE = "reconcile";
    public static final String STEP_PARITY = "parity";

    public static final String CTX_CURSOR_KEY = "cursor.key";
    public static final String CTX_CURSOR_UPDATED = "cursor.updated";

    public static final String PARAM_MODE = "mode";
    public static final String PARAM_RUN_KEY = "runKey";
    public static final String PARAM_DRY_RUN = "dryRun";
    public static final String PARAM_FROM = "from";
    public static final String PARAM_TO = "to";
    public static final String PARAM_TENANT = "tenant";

    private BatchConstants() {
    }
}
