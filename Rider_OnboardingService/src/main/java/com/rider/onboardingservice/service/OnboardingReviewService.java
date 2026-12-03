package com.rider.onboardingservice.service;

import com.rider.onboardingservice.domain.OnboardingDomainConstants;
import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.dto.ReviewItemResponse;
import com.rider.onboardingservice.exception.BadGatewayException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.integration.workflow.WorkflowIntegrationException;
import com.rider.onboardingservice.integration.workflow.WorkflowServiceClient;
import com.rider.onboardingservice.integration.workflow.dto.WorkflowTask;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * Admin-facing orchestration between OnboardingSubmission and Rider_WorkflowService's open
 * tasks. GET /api/v1/onboarding/admin/onboarding-reviews is a read path an admin dashboard polls, so it must
 * degrade gracefully (502-mapped BadGatewayException) rather than crash when WorkflowService
 * is unreachable — see #listOpenReviews. The approve/reject paths, by contrast, let
 * WorkflowIntegrationException propagate as-is (also 502-mapped, but a real failed action the
 * admin needs to see and retry), since kicking off a review completion is not a
 * best-effort/degradable read.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OnboardingReviewService {


    private final WorkflowServiceClient workflowServiceClient;
    private final OnboardingSubmissionService onboardingSubmissionService;

    public List<ReviewItemResponse> listOpenReviews() {
        return listOpenReviews(null);
    }

    /** The open reviews; with the reviewer's token, only those they may act on. */
    public List<ReviewItemResponse> listOpenReviews(String reviewerToken) {
        List<WorkflowTask> tasks;
        try {
            // Every process that reviews onboarding submissions, not only generic-review: a type may
            // name its own (see OnboardingTypeEntity#workflowProcessKey).
            tasks = workflowServiceClient.listTasks(null, OnboardingDomainConstants.SUBJECT_TYPE, reviewerToken);
        } catch (WorkflowIntegrationException e) {
            throw new BadGatewayException("Unable to load pending reviews from Rider_WorkflowService: " + e.getMessage());
        }

        return tasks.stream()
                .map(task -> {
                    String submissionId = subjectIdOf(task);
                    if (submissionId == null) {
                        return null;
                    }
                    OnboardingSubmissionEntity submission;
                    try {
                        submission = onboardingSubmissionService.getById(submissionId);
                    } catch (NotFoundException e) {
                        log.warn("Open review task {} references unknown submission {}", task.getTaskId(), submissionId);
                        return null;
                    }
                    return ReviewItemResponse.builder()
                            .taskId(task.getTaskId())
                            .stepName(task.getTaskName())
                            .submissionId(submission.getId())
                            .reference(submission.getReference())
                            .workflowInstanceId(submission.getWorkflowInstanceId())
                            .typeCode(submission.getTypeCode())
                            .subjectId(submission.getSubjectId())
                            .answers(onboardingSubmissionService.toResponse(submission).getAnswers())
                            .status(submission.getStatus())
                            .createdAt(parseCreatedAt(task.getCreatedAt(), submission.getCreatedAt()))
                            .build();
                })
                .filter(java.util.Objects::nonNull)
                .toList();
    }

    /** {@code actorId}: the admin approving, recorded in the workflow history. */
    public void approve(String submissionId, String actorId, String reviewerToken) {
        completeReview(submissionId, OnboardingDomainConstants.DECISION_APPROVED, null, actorId, reviewerToken);
    }

    public void reject(String submissionId, String reason, String actorId, String reviewerToken) {
        completeReview(submissionId, OnboardingDomainConstants.DECISION_REJECTED, reason, actorId, reviewerToken);
    }

    /**
     * Kicks off the task completion only — the submission's own status flips via the
     * async /internal/workflow-callback round-trip, not here (per the plan).
     */
    private void completeReview(String submissionId, String decision, String reason, String actorId, String reviewerToken) {
        OnboardingSubmissionEntity submission = onboardingSubmissionService.getById(submissionId);
        if (submission.getWorkflowInstanceId() == null) {
            throw new NotFoundException("Submission '" + submissionId + "' has no active review to " + decision.toLowerCase() + ".");
        }

        List<WorkflowTask> tasks = workflowServiceClient.listTasks(null, OnboardingDomainConstants.SUBJECT_TYPE);
        WorkflowTask matchingTask = tasks.stream()
                .filter(t -> submission.getWorkflowInstanceId().equals(t.getProcessInstanceId()))
                .findFirst()
                .orElseThrow(() -> new NotFoundException(
                        "No open review task found for submission '" + submissionId + "' (workflow instance "
                                + submission.getWorkflowInstanceId() + ")."));

        workflowServiceClient.completeTask(matchingTask.getTaskId(), decision, reason, actorId, reviewerToken);
    }

    /**
     * Sends a submission that is under review back to the applicant. Workflow records who returned it and why and ends
     * the review; the submission becomes NEEDS_CORRECTION with {@code reason} for the applicant, who fixes it and
     * submits again (which starts a new review).
     */
    @org.springframework.transaction.annotation.Transactional
    public void returnForCorrection(String submissionId, String reason, String actorId, String reviewerToken) {
        if (reason == null || reason.isBlank()) {
            throw new com.rider.onboardingservice.exception.OnboardingException("Say what the applicant needs to fix.");
        }
        OnboardingSubmissionEntity submission = onboardingSubmissionService.getById(submissionId);
        if (submission.getStatus() != com.rider.onboardingservice.domain.SubmissionStatus.UNDER_REVIEW
                || submission.getWorkflowInstanceId() == null) {
            throw new com.rider.onboardingservice.exception.ConflictException(
                    "Only a submission under review can be returned, not one that is " + submission.getStatus() + ".");
        }
        workflowServiceClient.returnInstance(submission.getWorkflowInstanceId(), reason.trim(), actorId, reviewerToken);
        onboardingSubmissionService.markReturned(submissionId, reason.trim());
    }

    private String subjectIdOf(WorkflowTask task) {
        if (task.getVariables() == null) {
            return null;
        }
        Object subjectId = task.getVariables().get("submissionId");
        return subjectId != null ? subjectId.toString() : null;
    }

    private Instant parseCreatedAt(String taskCreatedAt, Instant fallback) {
        try {
            return taskCreatedAt != null ? Instant.parse(taskCreatedAt) : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }
}
