package com.railcab.searchsync.application.sync;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.error.ParityMismatchException;
import com.railcab.searchsync.domain.error.RejectedRecordsException;
import com.railcab.searchsync.domain.error.SafetyAbortException;

/** Maps the outcome of a run to the process exit code (documented in docs/DESIGN.md section 4). */
public final class ExitCodes {

    public static final int OK = 0;
    public static final int FAILED = 1;
    public static final int INVALID = 2;
    public static final int REJECTED = 3;
    public static final int SAFETY_ABORT = 4;
    public static final int PARITY_MISMATCH = 5;

    private ExitCodes() {
    }

    /** The exit code for a failure, found by walking its cause chain; null means the run completed. */
    public static int of(Throwable failure) {
        if (failure == null) {
            return OK;
        }
        for (Throwable t = failure; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof InvalidJobException) {
                return INVALID;
            }
            if (t instanceof SafetyAbortException) {
                return SAFETY_ABORT;
            }
            if (t instanceof ParityMismatchException) {
                return PARITY_MISMATCH;
            }
            if (t instanceof RejectedRecordsException) {
                return REJECTED;
            }
        }
        return FAILED;
    }

    /** The result label used on metrics and in the log. */
    public static String label(int code) {
        return switch (code) {
            case OK -> "success";
            case INVALID -> "invalid";
            case REJECTED -> "rejected";
            case SAFETY_ABORT -> "aborted";
            case PARITY_MISMATCH -> "mismatch";
            default -> "failed";
        };
    }
}
