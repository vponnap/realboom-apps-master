package com.railcab.config.qa.domain;

/** Jenkins could not be reached or refused the build: HTTP 503. Never retried (starting a build is not idempotent). */
public class QaTriggerUnavailableException extends RuntimeException {

    public QaTriggerUnavailableException(String message) {
        super(message);
    }
}
