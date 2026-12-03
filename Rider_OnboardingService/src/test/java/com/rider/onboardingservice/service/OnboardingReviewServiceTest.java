package com.rider.onboardingservice.service;

import com.rider.onboardingservice.domain.OnboardingSubmissionEntity;
import com.rider.onboardingservice.domain.SubmissionStatus;
import com.rider.onboardingservice.dto.ReviewItemResponse;
import com.rider.onboardingservice.dto.SubmissionResponse;
import com.rider.onboardingservice.exception.BadGatewayException;
import com.rider.onboardingservice.exception.NotFoundException;
import com.rider.onboardingservice.integration.workflow.WorkflowIntegrationException;
import com.rider.onboardingservice.integration.workflow.WorkflowServiceClient;
import com.rider.onboardingservice.integration.workflow.dto.WorkflowTask;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OnboardingReviewServiceTest {

    private WorkflowServiceClient workflow;
    private OnboardingSubmissionService submissions;
    private OnboardingReviewService reviews;
    private OnboardingSubmissionEntity entity;

    @BeforeEach
    void setUp() {
        workflow = mock(WorkflowServiceClient.class);
        submissions = mock(OnboardingSubmissionService.class);
        reviews = new OnboardingReviewService(workflow, submissions);
        entity = new OnboardingSubmissionEntity();
        entity.setId("s1");
        entity.setTypeCode("DRIVER");
        entity.setStatus(SubmissionStatus.UNDER_REVIEW);
        entity.setWorkflowInstanceId("i1");
        entity.setCreatedAt(Instant.parse("2026-01-01T00:00:00Z"));
        when(submissions.getById("s1")).thenReturn(entity);
    }

    private static WorkflowTask task(String id, String instance, Map<String, Object> vars, String createdAt) {
        WorkflowTask t = new WorkflowTask();
        t.setTaskId(id);
        t.setProcessInstanceId(instance);
        t.setTaskName("Verify");
        t.setVariables(vars);
        t.setCreatedAt(createdAt);
        return t;
    }

    @Test
    void openReviewsJoinTasksToSubmissionsAndSkipTheOnesThatCannotBeResolved() {
        when(workflow.listTasks(null, "ONBOARDING_SUBMISSION", null)).thenReturn(List.of(
                task("t1", "i1", Map.of("submissionId", "s1"), "2026-02-02T00:00:00Z"),
                task("t2", "i2", Map.of("submissionId", "gone"), null),
                task("t3", "i3", null, null),
                task("t4", "i4", Map.of("x", 1), null),
                task("t5", "i1", Map.of("submissionId", "s1"), "garbage")));
        when(submissions.getById("gone")).thenThrow(new NotFoundException("no"));
        when(submissions.toResponse(entity)).thenReturn(SubmissionResponse.builder().answers(Map.of("a", "b")).build());

        List<ReviewItemResponse> items = reviews.listOpenReviews();

        assertEquals(2, items.size());
        assertEquals("t1", items.get(0).getTaskId());
        assertEquals(Instant.parse("2026-02-02T00:00:00Z"), items.get(0).getCreatedAt());
        assertEquals(Map.of("a", "b"), items.get(0).getAnswers());
        assertEquals(entity.getCreatedAt(), items.get(1).getCreatedAt());
    }

    @Test
    void workflowOutageOnListingBecomesBadGateway() {
        when(workflow.listTasks(null, "ONBOARDING_SUBMISSION", "tok")).thenThrow(new WorkflowIntegrationException("down"));
        assertThrows(BadGatewayException.class, () -> reviews.listOpenReviews("tok"));
    }

    @Test
    void approveAndRejectCompleteTheMatchingTask() {
        when(workflow.listTasks(null, "ONBOARDING_SUBMISSION")).thenReturn(List.of(
                task("other", "i9", null, null), task("t1", "i1", null, null)));

        reviews.approve("s1", "admin", "tok");
        verify(workflow).completeTask("t1", "APPROVED", null, "admin", "tok");
        reviews.reject("s1", "bad", "admin", null);
        verify(workflow).completeTask("t1", "REJECTED", "bad", "admin", null);
    }

    @Test
    void completingWithoutAnActiveReviewOrOpenTaskIsNotFound() {
        when(workflow.listTasks(null, "ONBOARDING_SUBMISSION")).thenReturn(List.of());
        assertThrows(NotFoundException.class, () -> reviews.approve("s1", "a", null));
        entity.setWorkflowInstanceId(null);
        assertThrows(NotFoundException.class, () -> reviews.reject("s1", "r", "a", null));
    }
}
