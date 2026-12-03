package com.railcab.config.changerequest;

import java.util.Map;

/**
 * Port to the maker-checker engine (Rider_WorkflowService change requests). Behind an interface so tests use a
 * fake. An implementation must never swallow a failure: when the request could not be submitted it throws
 * {@code ConfigException} with status 503, so a HIGH change is never applied without approval.
 */
public interface ChangeRequestGateway {

    /**
     * Submits a change request on behalf of the caller.
     *
     * @param submission  what to submit
     * @param bearerToken the caller's own bearer token (without the "Bearer " prefix), forwarded so the caller
     *                    is recorded as the maker
     * @return the created request
     */
    SubmittedChangeRequest submit(Submission submission, String bearerToken);

    /**
     * What is sent to Workflow.
     *
     * @param before the current state, exactly as this service hashes it later
     * @param after  the proposed state
     */
    record Submission(String subjectType, String subjectId, String title, String summary, Map<String, Object> before,
                      Map<String, Object> after, String callbackUrl, String comment) {
    }

    /** The request Workflow created. */
    record SubmittedChangeRequest(String id, String status) {
    }
}
