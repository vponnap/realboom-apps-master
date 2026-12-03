package com.rider.onboardingservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

@Entity
@Table(name = "onboarding_types")
@Data
public class OnboardingTypeEntity {

    @Id
    private String id;

    @Column(nullable = false, unique = true)
    private String code;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Column(nullable = false)
    private boolean active = true;

    /** Whether submissions for this type must go through Rider_WorkflowService's review
     *  process before being approved. When false, a submission that passes required-field
     *  validation is auto-approved immediately -- no Flowable process instance is ever started. */
    @Column(name = "requires_review", nullable = false)
    private boolean requiresReview = true;

    /** Key of the Rider_WorkflowService process that reviews this type's submissions; null = generic-review.
     *  The process itself (steps, names, approvers' order) is edited in the workflow service, not here. */
    @Column(name = "workflow_process_key")
    private String workflowProcessKey;
}
