package com.rider.admin.support.service;

import com.rider.admin.audit.service.AuditService;
import com.rider.admin.integration.workflow.WorkflowServiceClient;
import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.repository.SupportTicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Workflow delivers each review decision at least once and retries until it gets a 2xx, so the same decision can arrive
 * several times. Applying it again must change nothing, and a stale one must not overturn the ticket.
 */
class SupportWorkflowDecisionIdempotencyTest {

    private SupportTicketRepository repository;
    private SupportService service;
    private SupportTicket ticket;

    @BeforeEach
    void setUp() {
        repository = mock(SupportTicketRepository.class);
        service = new SupportService(repository, mock(DocumentStore.class), mock(AuditService.class), mock(WorkflowServiceClient.class),
                mock(SupportReplyNotifier.class), java.time.Clock.systemUTC());
        ticket = new SupportTicket();
        ticket.setStatus(SupportTicketStatus.PENDING_USER);
        ticket.setWorkflowInstanceId("inst-2");
        ticket.setResolutionNotes("fixed the fare");
        when(repository.findByIdOrThrow("t-1")).thenReturn(ticket);
        when(repository.save(ticket)).thenReturn(ticket);
    }

    @Test
    void aRejectionRepeatedDoesNotAppendTheReasonAgain() {
        service.applyWorkflowDecision("t-1", "inst-2", "REJECTED", "not enough detail");
        service.applyWorkflowDecision("t-1", "inst-2", "REJECTED", "not enough detail");

        assertEquals(SupportTicketStatus.IN_PROGRESS, ticket.getStatus());
        assertEquals("fixed the fare | Reopened: not enough detail", ticket.getResolutionNotes());
        verify(repository, times(1)).save(ticket);
    }

    @Test
    void anApprovalRepeatedKeepsTheFirstResolvedTime() {
        service.applyWorkflowDecision("t-1", "inst-2", "APPROVED", null);
        java.time.Instant firstResolvedAt = ticket.getResolvedAt();
        service.applyWorkflowDecision("t-1", "inst-2", "APPROVED", null);

        assertEquals(SupportTicketStatus.RESOLVED, ticket.getStatus());
        assertEquals(firstResolvedAt, ticket.getResolvedAt());
        verify(repository, times(1)).save(ticket);
    }

    @Test
    void aLateRejectionDoesNotReopenATicketThatWasResolved() {
        service.applyWorkflowDecision("t-1", "inst-2", "APPROVED", null);
        service.applyWorkflowDecision("t-1", "inst-2", "REJECTED", "late");

        assertEquals(SupportTicketStatus.RESOLVED, ticket.getStatus());
    }

    @Test
    void aDecisionFromAnEarlierReviewIsIgnored() {
        service.applyWorkflowDecision("t-1", "inst-1", "REJECTED", "old review");

        assertEquals(SupportTicketStatus.PENDING_USER, ticket.getStatus());
        verify(repository, never()).save(ticket);
    }
}
