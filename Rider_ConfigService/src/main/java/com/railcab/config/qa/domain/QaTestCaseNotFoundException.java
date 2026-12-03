package com.railcab.config.qa.domain;

/** No QA test case has the requested id. */
public class QaTestCaseNotFoundException extends RuntimeException {

    public QaTestCaseNotFoundException() {
        super(QaConstants.MESSAGE_TEST_CASE_NOT_FOUND);
    }
}
