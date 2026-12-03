package com.railcab.searchsync.domain.error;

/** A destructive operation was refused by a safety rule (threshold exceeded, not confirmed); nothing was changed (exit 4). */
public class SafetyAbortException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public SafetyAbortException(String message) {
        super(message);
    }
}
