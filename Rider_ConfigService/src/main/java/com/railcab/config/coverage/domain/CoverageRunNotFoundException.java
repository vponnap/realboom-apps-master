package com.railcab.config.coverage.domain;

/** No coverage run has the requested id. */
public class CoverageRunNotFoundException extends RuntimeException {

    public CoverageRunNotFoundException(String runId) {
        super("Coverage run not found");
    }
}
