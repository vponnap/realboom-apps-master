package com.railcab.config.qa.domain;

/** No QA run has the requested id. */
public class QaRunNotFoundException extends RuntimeException {

    public QaRunNotFoundException() {
        super(QaConstants.MESSAGE_RUN_NOT_FOUND);
    }
}
