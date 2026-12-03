package com.rider.admin.support.service;

import com.rider.admin.support.SupportConstants;
import com.rider.admin.integration.workflow.WorkflowIntegrationException;
import com.rider.admin.integration.workflow.WorkflowServiceClient;
import com.rider.admin.integration.workflow.dto.WorkflowTask;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.support.dto.SupportReviewItemResponse;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.repository.SupportTicketRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Admin-facing orchestration between SupportTicket and Rider_WorkflowService's open tasks for
 * the generic-review/SUPPORT_TICKET queue. Mirrors Rider_OnboardingService's
 * OnboardingReviewService closely (this is the second real consumer of that same generic
 * engine): GET /reviews is a dashboard-polled read path that degrades gracefully (502-mapped
 * riderException) rather than crash when WorkflowService is unreachable; confirm/reopen, by
 * contrast, let WorkflowIntegrationException propagate as a real, retryable 502 — kicking off a
 * review completion is not a best-effort/degradable action.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SupportReviewService {


    private final WorkflowServiceClient workflowServiceClient;
    private final SupportTicketRepository ticketRepository;

    public List<SupportReviewItemResponse> listOpenReviews() {
        List<WorkflowTask> tasks;
        try {
            tasks = workflowServiceClient.listTasks(SupportConstants.REVIEW_PROCESS_KEY, SupportConstants.SUBJECT_TYPE);
        } catch (WorkflowIntegrationException e) {
            throw new riderException(
                    "Unable to load pending resolution reviews from Rider_WorkflowService: " + e.getMessage(),
                    HttpStatus.BAD_GATEWAY, "WORKFLOW_UNAVAILABLE");
        }

        return tasks.stream()
                .map(task -> {
                    String ticketId = subjectIdOf(task);
                    if (ticketId == null) {
                        return null;
                    }
                    SupportTicket ticket;
                    try {
                        ticket = ticketRepository.findByIdOrThrow(ticketId);
                    } catch (Exception e) {
                        log.warn("Open review task {} references unknown support ticket {}", task.getTaskId(), ticketId);
                        return null;
                    }
                    return SupportReviewItemResponse.builder()
                            .taskId(task.getTaskId())
                            .ticketId(ticket.getId())
                            .ticketReference(ticket.getTicketReference())
                            .resolutionNotes(ticket.getResolutionNotes())
                            .raisedById(ticket.getRaisedById())
                            .raisedByType(ticket.getRaisedByType())
                            .status(ticket.getStatus())
                            .createdAt(parseCreatedAt(task.getCreatedAt(), ticket.getUpdatedAt()))
                            .build();
                })
                .filter(Objects::nonNull)
                .toList();
    }

    public void confirm(String ticketId) {
        completeReview(ticketId, "APPROVED", null);
    }

    public void reopen(String ticketId, String reason) {
        completeReview(ticketId, "REJECTED", reason);
    }

    /**
     * Kicks off the task completion only — the ticket's own status flips via the async
     * /internal/workflow-callback round-trip, not here (same pattern as
     * Rider_OnboardingService's OnboardingReviewService#completeReview).
     */
    private void completeReview(String ticketId, String decision, String reason) {
        SupportTicket ticket = ticketRepository.findByIdOrThrow(ticketId);
        if (ticket.getWorkflowInstanceId() == null) {
            throw riderException.notFound("An active resolution review for ticket '" + ticketId + "'");
        }

        List<WorkflowTask> tasks = workflowServiceClient.listTasks(SupportConstants.REVIEW_PROCESS_KEY, SupportConstants.SUBJECT_TYPE);
        WorkflowTask matchingTask = tasks.stream()
                .filter(t -> ticket.getWorkflowInstanceId().equals(t.getProcessInstanceId()))
                .findFirst()
                .orElseThrow(() -> riderException.notFound(
                        "An open review task for ticket '" + ticketId + "' (workflow instance "
                                + ticket.getWorkflowInstanceId() + ")"));

        workflowServiceClient.completeTask(matchingTask.getTaskId(), decision, reason);
    }

    private String subjectIdOf(WorkflowTask task) {
        if (task.getVariables() == null) {
            return null;
        }
        // Mirrors Rider_OnboardingService's OnboardingReviewService#subjectIdOf, which reads its
        // own custom "submissionId" variable rather than relying on a bare "subjectId" process
        // variable -- SupportService#requestResolutionReview sets "ticketId" the same way.
        Object ticketId = task.getVariables().get("ticketId");
        return ticketId != null ? ticketId.toString() : null;
    }

    private Instant parseCreatedAt(String taskCreatedAt, Instant fallback) {
        try {
            return taskCreatedAt != null ? Instant.parse(taskCreatedAt) : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }
}
