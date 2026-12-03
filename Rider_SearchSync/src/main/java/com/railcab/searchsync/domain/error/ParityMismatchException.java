package com.railcab.searchsync.domain.error;

/** The sampled source rows and the live index disagree above the tolerance (exit code 5). */
public class ParityMismatchException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public ParityMismatchException(String message) {
        super(message);
    }
}
