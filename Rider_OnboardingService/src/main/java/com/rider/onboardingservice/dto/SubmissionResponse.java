package com.rider.onboardingservice.dto;

import com.rider.onboardingservice.domain.SubmissionStatus;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.Map;

@Data
@Builder
public class SubmissionResponse {
    private String id;
    /** The short reference the submission is quoted by, e.g. DRV-2026-000042. */
    private String reference;
    private String typeCode;
    private int schemaVersion;
    private String subjectId;
    private SubmissionStatus status;
    private Map<String, Object> answers;
    private String workflowInstanceId;
    private String rejectionReason;
    /** What the applicant has to fix, while the status is NEEDS_CORRECTION. */
    private String returnReason;
    /** Workflow instances of earlier review rounds, oldest first. */
    private java.util.List<String> previousWorkflowInstanceIds;
    /** The organization the submission belongs to, if any. */
    private String tenantId;
    /** The franchise a driver submission places the driver in, or null (company-run, or not a driver). */
    private String franchiseId;
    private Instant createdAt;
    private Instant updatedAt;
    /** DOCUMENT fields + uploaded files; populated only by the admin detail endpoint. */
    private java.util.List<DocumentRef> documents;
}
