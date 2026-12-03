package com.railcab.config.qa.adapter.out.jenkins;

/** Wire values of the Jenkins call: build parameter names and path pieces. */
public final class QaJenkinsConstants {

    private QaJenkinsConstants() {
    }

    public static final String PARAM_TAGS = "TAGS";
    public static final String PARAM_TEST_ENV = "TEST_ENV";
    public static final String PARAM_RELEASE = "RELEASE";
    public static final String PARAM_SUITE = "SUITE";
    public static final String PARAM_TEST_SET_ID = "TEST_SET_ID";
    public static final String PARAM_TRIGGERED_BY = "TRIGGERED_BY";
    public static final String PARAM_WORKSPACE = "WORKSPACE";

    public static final String JOB_SEGMENT = "/job/";
    public static final String BUILD_WITH_PARAMETERS = "/buildWithParameters";
    public static final String JOB_SEPARATOR = "/";
    public static final String LOCATION_HEADER = "Location";
}
