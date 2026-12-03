package com.matrimonial.api.service.workflow;

import java.util.Map;

/** Port to Rider_WorkflowService: starts the review flow for something this API owns. */
public interface WorkflowClient {

    /**
     * Starts a process instance for one subject. The decision is posted back to
     * {@code /api/v1/internal/workflow/callback} when the flow ends.
     *
     * @param processKey  the deployed process, e.g. {@code matrimony-profile-review}
     * @param subjectType what is being reviewed; picks the {@link WorkflowDecisionHandler} that applies the outcome
     * @param subjectId   the id of the thing being reviewed
     * @param variables   extra process variables (kept small; ids and labels, not documents)
     * @return the new instance id
     * @throws com.railcab.resilient.DownstreamUnavailableException when the workflow service cannot be reached
     */
    String start(String processKey, String subjectType, String subjectId, Map<String, Object> variables);
}
