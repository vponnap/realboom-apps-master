package com.rider.workflowservice.service;

/** Fixed values of the "does this process exist" lookup. */
public final class ProcessAvailabilityConstants {

    /** 400 message when the process key or the organization is missing or blank. */
    public static final String MSG_PARAMS_REQUIRED = "processKey and tenantId are required.";

    private ProcessAvailabilityConstants() {
    }
}
