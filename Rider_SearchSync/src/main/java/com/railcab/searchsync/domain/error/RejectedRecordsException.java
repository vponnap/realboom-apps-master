package com.railcab.searchsync.domain.error;

/** The run finished but records were rejected, or the target is missing documents (exit code 3). */
public class RejectedRecordsException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public RejectedRecordsException(String message) {
        super(message);
    }
}
