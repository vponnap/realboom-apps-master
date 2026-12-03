package com.rider.admin.support.service;

import com.rider.admin.audit.service.AuditService;
import com.rider.admin.integration.workflow.WorkflowServiceClient;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.support.model.RefundRequest;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.model.MessageSender;
import com.rider.admin.support.model.TicketMessage;
import com.rider.admin.support.repository.SupportTicketRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Support ticket lifecycle, workflow hand-off and SLA numbers. */
class SupportServiceTest {

    private static final AuthContext AGENT = new AuthContext("agent-1", "SUPPORT");

    private SupportTicketRepository tickets;
    private DocumentStore store;
    private AuditService audit;
    private WorkflowServiceClient workflow;
    private SupportReplyNotifier notifier;
    private SupportService service;

    @BeforeEach
    void setUp() {
        tickets = mock(SupportTicketRepository.class);
        store = mock(DocumentStore.class);
        audit = mock(AuditService.class);
        workflow = mock(WorkflowServiceClient.class);
        notifier = mock(SupportReplyNotifier.class);
        service = new SupportService(tickets, store, audit, workflow, notifier,
                Clock.fixed(Instant.parse("2026-11-04T10:00:00Z"), ZoneOffset.UTC));
        ReflectionTestUtils.setField(service, "selfUrl", "http://admin:9005");
        when(tickets.save(any(SupportTicket.class))).thenAnswer(i -> i.getArgument(0));
    }

    private SupportTicket ticket(String id, SupportTicketStatus status) {
        SupportTicket t = new SupportTicket();
        t.setId(id);
        t.setStatus(status);
        when(tickets.findByIdOrThrow(id)).thenReturn(t);
        return t;
    }

    @Test
    void findAllAndFindByIdDelegate() {
        SupportTicket t = ticket("t1", SupportTicketStatus.OPEN);
        when(tickets.findAll(eq(SupportTicketStatus.OPEN), eq("a"), eq(""), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(t)));
        PageResponse<SupportTicket> page = service.findAll(SupportTicketStatus.OPEN, "a", 0, 10, AGENT);
        assertThat(page.getContent()).containsExactly(t);
        assertThat(service.findById("t1", AGENT)).isSameAs(t);
    }

    @Test
    void assignMovesTheTicketInProgress() {
        ticket("t1", SupportTicketStatus.OPEN);
        SupportTicket out = service.assign("t1", "agent-9", AGENT);
        assertThat(out.getAssignedTo()).isEqualTo("agent-9");
        assertThat(out.getStatus()).isEqualTo(SupportTicketStatus.IN_PROGRESS);
    }

    @Test
    void createKeepsAnExistingReferenceOrGeneratesOne() {
        SupportTicket withRef = new SupportTicket();
        withRef.setTicketReference("MY-1");
        assertThat(service.create(withRef, AGENT).getTicketReference()).isEqualTo("MY-1");
        assertThat(service.create(new SupportTicket(), AGENT).getTicketReference()).startsWith("TKT-").hasSize(12);
    }

    @Test
    void resolveRecordsWhoAndWhenAndAudits() {
        ticket("t1", SupportTicketStatus.IN_PROGRESS);
        SupportTicket out = service.resolve("t1", "done", AGENT);
        assertThat(out.getStatus()).isEqualTo(SupportTicketStatus.RESOLVED);
        assertThat(out.getResolvedBy()).isEqualTo("agent-1");
        assertThat(out.getResolutionNotes()).isEqualTo("done");
        assertThat(out.getResolvedAt()).isNotNull();
        verify(audit).log(eq("agent-1"), eq("SUPPORT"), eq("ticket.resolve"), eq("SupportTicket"), eq("t1"),
                any(), any(), eq(true), any(), any(), any());
    }

    @Test
    void requestResolutionReviewParksTheTicketAndStoresTheWorkflowInstance() {
        SupportTicket t = ticket("t1", SupportTicketStatus.IN_PROGRESS);
        t.setTicketReference("TKT-1");
        when(workflow.startReview(eq("SUPPORT_TICKET"), eq("t1"), eq("generic-review"), any(), anyMap())).thenReturn("inst-7");

        SupportTicket out = service.requestResolutionReview("t1", "fixed", AGENT);

        assertThat(out.getStatus()).isEqualTo(SupportTicketStatus.PENDING_USER);
        assertThat(out.getWorkflowInstanceId()).isEqualTo("inst-7");
        @SuppressWarnings("unchecked") ArgumentCaptor<Map<String, Object>> vars = ArgumentCaptor.forClass(Map.class);
        verify(workflow).startReview(any(), any(), any(), eq("http://admin:9005/api/internal/workflow-callback"), vars.capture());
        assertThat(vars.getValue()).containsEntry("ticketId", "t1").containsEntry("ticketReference", "TKT-1")
                .containsEntry("resolutionNotes", "fixed");
    }

    @Test
    void requestResolutionReviewToleratesMissingReferenceAndNotes() {
        ticket("t1", SupportTicketStatus.IN_PROGRESS);
        when(workflow.startReview(any(), any(), any(), any(), anyMap())).thenReturn("i");
        service.requestResolutionReview("t1", null, AGENT);
        @SuppressWarnings("unchecked") ArgumentCaptor<Map<String, Object>> vars = ArgumentCaptor.forClass(Map.class);
        verify(workflow).startReview(any(), any(), any(), any(), vars.capture());
        assertThat(vars.getValue()).containsEntry("ticketReference", "").containsEntry("resolutionNotes", "");
    }

    @Test
    void decisionFromAnEarlierReviewIsIgnored() {
        SupportTicket t = ticket("t1", SupportTicketStatus.PENDING_USER);
        t.setWorkflowInstanceId("new");
        service.applyWorkflowDecision("t1", "old", "APPROVED", null);
        assertThat(t.getStatus()).isEqualTo(SupportTicketStatus.PENDING_USER);
        verify(tickets, never()).save(any());
    }

    @Test
    void approvalResolvesAndRejectionWithoutReasonReopensWithoutChangingNotes() {
        SupportTicket t = ticket("t1", SupportTicketStatus.PENDING_USER);
        service.applyWorkflowDecision("t1", "approved", null);
        assertThat(t.getStatus()).isEqualTo(SupportTicketStatus.RESOLVED);

        SupportTicket r = ticket("t2", SupportTicketStatus.PENDING_USER);
        r.setResolutionNotes("n");
        service.applyWorkflowDecision("t2", null, "rejected", " ");
        assertThat(r.getStatus()).isEqualTo(SupportTicketStatus.IN_PROGRESS);
        assertThat(r.getResolutionNotes()).isEqualTo("n");

        SupportTicket fresh = ticket("t3", SupportTicketStatus.PENDING_USER);
        service.applyWorkflowDecision("t3", "rejected", "unclear");
        assertThat(fresh.getResolutionNotes()).isEqualTo("Reopened: unclear");
    }

    @Test
    void rejectionOfATicketNotAwaitingConfirmationAndUnknownDecisionsDoNothingHarmful() {
        SupportTicket t = ticket("t1", SupportTicketStatus.RESOLVED);
        service.applyWorkflowDecision("t1", "REJECTED", "late");
        assertThat(t.getStatus()).isEqualTo(SupportTicketStatus.RESOLVED);
        verify(tickets, never()).save(any());

        SupportTicket u = ticket("t2", SupportTicketStatus.PENDING_USER);
        service.applyWorkflowDecision("t2", "MAYBE", null);
        assertThat(u.getStatus()).isEqualTo(SupportTicketStatus.PENDING_USER);
    }

    @Test
    void escalateAppendsAnAdminMessageEvenWhenThereWereNone() {
        SupportTicket t = ticket("t1", SupportTicketStatus.OPEN);
        t.setMessages(null);
        SupportTicket out = service.escalate("t1", "needs lead", AGENT);
        assertThat(out.getStatus()).isEqualTo(SupportTicketStatus.ESCALATED);
        assertThat(out.getMessages()).singleElement().satisfies(m -> {
            assertThat(m.getMessageText()).isEqualTo("needs lead");
            assertThat(m.getSenderType()).isEqualTo("ADMIN");
            assertThat(m.getSenderId()).isEqualTo("agent-1");
            assertThat(m.isInternal()).as("escalation notes are staff-only").isTrue();
            assertThat(m.getSender()).isEqualTo(MessageSender.SUPPORT);
        });
    }

    @Test
    void addMessageAppendsToExistingMessages() {
        SupportTicket t = ticket("t1", SupportTicketStatus.OPEN);
        TicketMessage first = new TicketMessage();
        t.setMessages(new java.util.ArrayList<>(List.of(first)));
        SupportTicket out = service.addMessage("t1", "hello", false, AGENT);
        assertThat(out.getMessages()).hasSize(2);
        assertThat(out.getMessages().get(0)).isSameAs(first);
        assertThat(out.getMessages().get(1).getMessageText()).isEqualTo("hello");
        assertThat(out.getMessages().get(1).getSenderType()).isEqualTo("ADMIN");
        t.setMessages(null);
        assertThat(service.addMessage("t1", "again", false, AGENT).getMessages()).hasSize(1);
        verify(notifier, never()).notifyReply(any(), any(), any());
    }

    @Test
    void slaReportCountsOpenAndBreachedTickets() {
        when(store.count(eq(SupportTicket.class), any(DocQuery.class))).thenReturn(5L, 2L);
        assertThat(service.getSlaReport()).containsEntry("total_open", 5L).containsEntry("sla_breached", 2L);
    }

    @Test
    void initiateRefundStartsPendingAndAudits() {
        RefundRequest refund = new RefundRequest();
        when(store.save(refund)).thenAnswer(i -> {
            refund.setId("r1");
            return refund;
        });
        RefundRequest out = service.initiateRefund(refund, AGENT);
        assertThat(out.getStatus()).isEqualTo("PENDING");
        verify(audit).log(eq("agent-1"), any(), eq("refund.initiate"), eq("RefundRequest"), eq("r1"),
                any(), any(), eq(true), any(), any(), any());
    }

    @Test
    void slaCountsAreLimitedToTheVerifiedOrganization() {
        var caller = new AuthContext("a", "SUPPORT", "org-a", List.of("SUPPORT"), null);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(caller, null, List.of()));
        try {
            service.getSlaReport();
            ArgumentCaptor<DocQuery> queries = ArgumentCaptor.forClass(DocQuery.class);
            verify(store, org.mockito.Mockito.times(2)).count(eq(SupportTicket.class), queries.capture());
            assertThat(queries.getAllValues()).allSatisfy(query -> {
                assertThat(query.clauses()).anySatisfy(clause -> {
                    assertThat(clause.field()).isEqualTo("tenantId");
                    assertThat(clause.op()).isEqualTo(DocQuery.Op.EQ);
                    assertThat(clause.value()).isEqualTo("org-a");
                });
            });
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }
}
