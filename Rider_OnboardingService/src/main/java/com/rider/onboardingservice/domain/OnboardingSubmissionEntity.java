package com.rider.onboardingservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** See OnboardingSchemaEntity's javadoc for why {@code answers} is a raw JSON String backed by JSONB. */
@Entity
@Table(name = "onboarding_submissions")
@Data
public class OnboardingSubmissionEntity {

    @Id
    private String id;

    @Column(name = "type_code", nullable = false)
    private String typeCode;

    @Column(name = "schema_version", nullable = false)
    private int schemaVersion;

    @Column(name = "subject_id")
    private String subjectId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SubmissionStatus status;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String answers;

    @Column(name = "workflow_instance_id")
    private String workflowInstanceId;

    @Column(name = "rejection_reason", length = 2000)
    private String rejectionReason;

    /** The short reference the submission is quoted by, e.g. DRV-2026-000042. */
    @Column(name = "reference", length = 40)
    private String reference;

    @Column(name = "return_reason", length = 2000)
    private String returnReason;

    /** Workflow instances of earlier review rounds, comma separated, oldest first. */
    @Column(name = "previous_workflow_instance_ids")
    private String previousWorkflowInstanceIds;

    /** The organization the submission was created for; null for one stored before organizations (visible to all). */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    /** The email address the applicant proved they control (set by the service, never from the request); null if not verified. */
    @Column(name = "email_verified_for", length = 254)
    private String emailVerifiedFor;

    /**
     * The franchise (of the submission's organization) a driver is placed in, checked with Rider_FranchiseService when the
     * submission was created; null = company-run, and for every other type. Never taken from the answers.
     */
    @Column(name = "franchise_id", length = 64)
    private String franchiseId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();
}
