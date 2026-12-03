package com.railcab.train.reconciliation;

/** Constants of the reconciliation job. */
public final class ReconciliationConstants {

    private ReconciliationConstants() {
    }

    /** Name of the scheduler lease: only one instance runs the job at a time. */
    public static final String LOCK_NAME = "train-reconciliation";
    /** Extra lease time on top of the interval, so a slow cycle is not overlapped by another instance. */
    public static final long LOCK_MARGIN_MS = 120_000L;
    /** Actor recorded for changes made by the job. */
    public static final String SYSTEM_ACTOR = "system";

    // ---- IRCTC booking statuses ----
    public static final String IRCTC_PENDING = "PENDING";
    public static final String IRCTC_SUCCESS = "SUCCESS";
    public static final String IRCTC_FAILED = "FAILED";

    // ---- reconciliation_status values ----
    /** Not settled yet; the job keeps asking IRCTC. */
    public static final String RECON_PENDING = "PENDING";
    /** IRCTC gave a final answer (ticketed or failed). */
    public static final String RECON_COMPLETED = "COMPLETED";
    /** IRCTC never gave an answer within the attempt limit; operations must decide. */
    public static final String RECON_MANUAL_REVIEW = "MANUAL_REVIEW";

    public static final String PAYMENT_PAID = "PAID";
    public static final String REFUND_NONE = "NONE";
    public static final String REFUND_FAILED = "FAILED";

    /** Longest IRCTC failure reason kept in the notes. */
    public static final int MAX_REASON_LENGTH = 300;
    /** Rows per admin list. */
    public static final int ADMIN_LIST_LIMIT = 200;
    /** Rows scanned when counting unverified payments. */
    public static final int UNVERIFIED_SCAN_LIMIT = 500;

    // ---- metrics ----
    public static final String METRIC_OUTCOME = "train.reconciliation.outcome";
    public static final String METRIC_AUTO_REFUND = "train.reconciliation.auto_refund";
    public static final String METRIC_SETTLE = "train.reconciliation.cancellation_settle";
    public static final String METRIC_SKIPPED = "train.reconciliation.skipped_runs";
    public static final String METRIC_UNVERIFIED = "train.reconciliation.unverified_payments";
}
