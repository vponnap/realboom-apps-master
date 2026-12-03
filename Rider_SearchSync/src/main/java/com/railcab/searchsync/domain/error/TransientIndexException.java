package com.railcab.searchsync.domain.error;

/** The search index is temporarily unavailable or overloaded (429, 502, 503, 504, I/O); worth retrying. */
public class TransientIndexException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;

    public TransientIndexException(int status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    /** The HTTP status, or 0 for an I/O failure without a response. */
    public int status() {
        return status;
    }
}
