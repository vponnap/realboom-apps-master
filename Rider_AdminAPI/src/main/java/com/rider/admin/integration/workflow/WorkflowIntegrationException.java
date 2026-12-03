package com.rider.admin.integration.workflow;

/**
 * Thrown on ANY failure talking to Rider_WorkflowService from {@link WorkflowServiceClient}.
 * Mirrors Rider_OnboardingService's WorkflowIntegrationException: a failed review-start or
 * task-complete must never be a silently-dropped side effect.
 */
public class WorkflowIntegrationException extends RuntimeException {
    public WorkflowIntegrationException(String message) {
        super(message);
    }

    public WorkflowIntegrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
