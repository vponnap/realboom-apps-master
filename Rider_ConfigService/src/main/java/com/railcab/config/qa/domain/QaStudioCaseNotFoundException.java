package com.railcab.config.qa.domain;

/** No studio case has the requested id. */
public class QaStudioCaseNotFoundException extends RuntimeException {

    public QaStudioCaseNotFoundException() {
        super(QaConstants.MESSAGE_STUDIO_NOT_FOUND);
    }
}
