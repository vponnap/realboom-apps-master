package com.railcab.searchsync.domain.error;

/** The search index refused the request for a reason retrying cannot fix (authentication, mapping, bad request). */
public class FatalIndexException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;

    public FatalIndexException(int status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public int status() {
        return status;
    }
}
