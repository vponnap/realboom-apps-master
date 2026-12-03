package com.rider.admin.support.service;

import com.rider.admin.integration.workflow.WorkflowIntegrationException;
import com.rider.admin.integration.workflow.WorkflowServiceClient;
import com.rider.admin.integration.workflow.dto.WorkflowTask;
import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.support.dto.SupportReviewItemResponse;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.repository.SupportTicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The supervisor review queue for support-ticket resolutions. */
class SupportReviewServiceTest {

    private WorkflowServiceClient workflow;
    private SupportTicketRepository tickets;
    private SupportReviewService service;

    @BeforeEach
    void setUp() {
        workflow = mock(WorkflowServiceClient.class);
        tickets = mock(SupportTicketRepository.class);
        service = new SupportReviewService(workflow, tickets);
    }

    private static WorkflowTask task(String taskId, String instanceId, String ticketId, String createdAt) {
        WorkflowTask t = new WorkflowTask();
        t.setTaskId(taskId);
        t.setProcessInstanceId(instanceId);
        t.setCreatedAt(createdAt);
        if (ticketId != null) {
            t.setVariables(Map.of("ticketId", ticketId));
        }
        return t;
    }

    private SupportTicket ticket(String id, String instance) {
        SupportTicket t = new SupportTicket();
        t.setId(id);
        t.setTicketReference("TKT-" + id);
        t.setStatus(SupportTicketStatus.PENDING_USER);
        t.setWorkflowInstanceId(instance);
        t.setUpdatedAt(Instant.parse("2026-06-01T00:00:00Z"));
        when(tickets.findByIdOrThrow(id)).thenReturn(t);
        return t;
    }

    @Test
    void openReviewsJoinTasksWithTheirTicketsAndSkipUnusableTasks() {
        ticket("t1", "i1");
        ticket("t2", "i2");
        when(tickets.findByIdOrThrow("gone")).thenThrow(riderException.notFound("Ticket"));
        WorkflowTask noVars = new WorkflowTask();
        when(workflow.listTasks("generic-review", "SUPPORT_TICKET")).thenReturn(List.of(
                task("k1", "i1", "t1", "2026-06-10T10:00:00Z"),
                task("k2", "i2", "t2", "not a date"),
                task("k3", "i3", "gone", null),
                task("k4", "i4", null, null),
                noVars));

        List<SupportReviewItemResponse> items = service.listOpenReviews();

        assertThat(items).hasSize(2);
        assertThat(items.get(0).getCreatedAt()).isEqualTo(Instant.parse("2026-06-10T10:00:00Z"));
        assertThat(items.get(0).getTicketReference()).isEqualTo("TKT-t1");
        assertThat(items.get(1).getCreatedAt()).isEqualTo(Instant.parse("2026-06-01T00:00:00Z"));
    }

    @Test
    void openReviewsWhenWorkflowIsDownIsABadGatewayNotAnEmptyList() {
        when(workflow.listTasks(any(), any())).thenThrow(new WorkflowIntegrationException("down"));
        assertThatThrownBy(() -> service.listOpenReviews()).isInstanceOfSatisfying(riderException.class, e -> {
            assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
            assertThat(e.getMessage()).contains("down");
        });
    }

    @Test
    void confirmCompletesTheMatchingTaskAsApproved() {
        ticket("t1", "i1");
        when(workflow.listTasks(any(), any())).thenReturn(List.of(task("other", "i9", "x", null), task("k1", "i1", "t1", null)));

        service.confirm("t1");

        verify(workflow).completeTask("k1", "APPROVED", null);
    }

    @Test
    void reopenCompletesTheTaskAsRejectedWithTheReason() {
        ticket("t1", "i1");
        when(workflow.listTasks(any(), any())).thenReturn(List.of(task("k1", "i1", "t1", null)));

        service.reopen("t1", "not enough detail");

        verify(workflow).completeTask("k1", "REJECTED", "not enough detail");
    }

    @Test
    void confirmWithoutAnActiveReviewOrOpenTaskIsNotFound() {
        ticket("t1", null);
        assertThatThrownBy(() -> service.confirm("t1")).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));

        ticket("t2", "i2");
        when(workflow.listTasks(any(), any())).thenReturn(List.of());
        assertThatThrownBy(() -> service.confirm("t2")).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(workflow, never()).completeTask(any(), any(), any());
    }
}
