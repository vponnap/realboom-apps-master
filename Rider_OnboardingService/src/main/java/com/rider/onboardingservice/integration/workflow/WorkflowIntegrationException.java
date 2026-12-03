package com.rider.onboardingservice.integration.workflow;

/**
 * Thrown on ANY failure talking to Rider_WorkflowService from {@link WorkflowServiceClient}.
 * Unlike best-effort/notification-style clients elsewhere in this platform (e.g.
 * NmsServiceClient.notify()), startReview/completeTask failures are real errors the caller
 * (and ultimately the admin) needs to know about — never silently swallowed.
 */
public class WorkflowIntegrationException extends RuntimeException {
    public WorkflowIntegrationException(String message) {
        super(message);
    }

    public WorkflowIntegrationException(String message, Throwable cause) {
        super(message, cause);
    }
}
