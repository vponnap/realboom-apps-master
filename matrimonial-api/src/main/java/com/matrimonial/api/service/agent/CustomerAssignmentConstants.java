package com.matrimonial.api.service.agent;

/** Reasons recorded on a customer's agent assignment. */
public final class CustomerAssignmentConstants {

    /** The agent who onboarded the customer. */
    public static final String REASON_ONBOARDED = "ONBOARDED";
    /** Moved to another agent or to the franchise pool by a franchise person or HQ. */
    public static final String REASON_REASSIGNED = "REASSIGNED";
    /** Fewest tenants fall back to this only for legacy accounts that carry no organization. */
    public static final String LEGACY_TENANT = "default";

    private CustomerAssignmentConstants() {
    }
}
