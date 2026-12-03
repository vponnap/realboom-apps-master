package com.rider.onboardingservice.readiness.application;

/** Port: asks the workflow engine whether a review process can be started. Implemented by an outbound adapter. */
public interface ReviewProcessLookup {

    /**
     * @param processKey the process definition key
     * @param tenantId   the organization
     * @return true when the process exists for the organization and can be started
     * @throws ReviewProcessLookupException when the workflow engine could not answer
     */
    boolean exists(String processKey, String tenantId);
}
