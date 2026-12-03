package com.matrimonial.api.service.workflow;

/**
 * Applies the outcome of one kind of review flow (profile review, photo verification, RM case). Delivery is at least
 * once, so {@link #apply} must be idempotent: applying the same decision twice changes nothing the second time.
 */
public interface WorkflowDecisionHandler {

    /** The {@code subjectType} this handler owns. */
    String subjectType();

    void apply(WorkflowDecision decision);
}
