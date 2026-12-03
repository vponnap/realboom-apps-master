package com.rider.workflowservice.dto;

import java.util.Map;

/**
 * Deliberately generic — this service stays domain-agnostic, so it does not require or
 * validate any particular key (e.g. "decision") here. Callers are expected to include whatever
 * variables the target process's gateways/conditions expect; those get passed straight through
 * to TaskService.complete.
 *
 * <p>{@code actorId} and {@code comment} are for the history of the request. {@code actorId} is who made
 * the decision, and is honoured only when the caller is a backend service acting for a person (for
 * example Onboarding's Approve button): a signed-in person is always recorded as themselves. {@code comment}
 * is the note that goes with the decision; when absent, a string {@code reason} variable is used.
 */
public record CompleteTaskRequest(Map<String, Object> variables, String actorId, String comment) {

    public CompleteTaskRequest(Map<String, Object> variables) {
        this(variables, null, null);
    }
}
