package com.railcab.searchsync.domain.error;

/** A job definition or the run options are invalid; raised before anything is read or written (exit code 2). */
public class InvalidJobException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public InvalidJobException(String message) {
        super(message);
    }
}
