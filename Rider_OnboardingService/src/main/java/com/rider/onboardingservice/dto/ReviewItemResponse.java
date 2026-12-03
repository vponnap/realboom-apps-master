package com.rider.onboardingservice.dto;

import com.rider.onboardingservice.domain.SubmissionStatus;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.Map;

/** One row of GET /api/v1/onboarding/admin/onboarding-reviews — an open WorkflowService task enriched with its OnboardingSubmission. */
@Data
@Builder
public class ReviewItemResponse {
    private String taskId;
    /** The review step this submission is waiting at, e.g. "Verify documents" or "Final approval". */
    private String stepName;
    private String submissionId;
    /** The short reference of the submission, e.g. DRV-2026-000042. */
    private String reference;
    /** The workflow instance of this submission: its end-to-end history lives there. */
    private String workflowInstanceId;
    private String typeCode;
    private String subjectId;
    private Map<String, Object> answers;
    private SubmissionStatus status;
    private Instant createdAt;
}
