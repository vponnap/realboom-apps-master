package com.railcab.config.qa.domain;

/** No QA test set has the requested id. */
public class QaTestSetNotFoundException extends RuntimeException {

    public QaTestSetNotFoundException() {
        super(QaConstants.MESSAGE_TEST_SET_NOT_FOUND);
    }
}
