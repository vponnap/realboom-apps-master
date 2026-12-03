package com.railcab.config.qa.domain;

/** A change clashed with another one (a name already taken, or a version that is no longer current): HTTP 409. */
public class QaConflictException extends RuntimeException {

    public QaConflictException(String message) {
        super(message);
    }
}
