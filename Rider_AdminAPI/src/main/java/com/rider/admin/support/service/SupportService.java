package com.rider.admin.support.service;

import com.rider.admin.support.HelpdeskConstants;
import com.rider.admin.support.SupportConstants;
import com.rider.admin.support.model.MessageSender;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.integration.workflow.WorkflowServiceClient;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.shared.security.TenantAccess;
import com.rider.admin.support.model.RefundRequest;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.model.TicketMessage;
import com.rider.admin.support.repository.SupportTicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;

/**
 * Support-ticket lifecycle (OPEN -> IN_PROGRESS -> RESOLVED) plus, as of the
 * Rider_WorkflowService integration, the resolution-confirmation review sub-flow: instead of an
 * agent flipping a ticket straight to RESOLVED, {@link #requestResolutionReview} parks it at
 * PENDING_USER and hands off to Rider_WorkflowService's generic-review process (the SECOND real
 * consumer of that engine, after Rider_OnboardingService) for a supervisor to confirm or reject.
 * The final RESOLVED/IN_PROGRESS transition happens asynchronously via the
 * /internal/workflow-callback round-trip (see {@link #applyWorkflowDecision}), mirroring
 * Rider_OnboardingService's OnboardingSubmissionService#submit / #applyWorkflowDecision pattern.
 */
@Service
@RequiredArgsConstructor
public class SupportService {


    private final SupportTicketRepository ticketRepository;
    private final DocumentStore store;
    private final AuditService auditService;
    private final WorkflowServiceClient workflowServiceClient;
    private final SupportReplyNotifier replyNotifier;
    private final Clock clock;

    @Value("${admin.service.self-url:http://localhost:9005}")
    private String selfUrl;

    /**
     * Staff list, newest first: staff tickets and the ones customers and drivers opened from the apps. Limited to the
     * caller's organization; tickets stored before organizations belong only to default.
     */
    public PageResponse<SupportTicket> findAll(SupportTicketStatus status, String assignedTo, int page, int size, AuthContext auth) {
        var pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return PageResponse.of(ticketRepository.findAll(status, assignedTo, tenantOf(auth), pageable));
    }

    public SupportTicket findById(String id, AuthContext auth) {
        return findForStaff(id, auth);
    }

    public SupportTicket assign(String id, String agentId, AuthContext auth) {
        SupportTicket ticket = findForStaff(id, auth);
        ticket.setAssignedTo(agentId);
        ticket.setStatus(SupportTicketStatus.IN_PROGRESS);
        return ticketRepository.save(ticket);
    }

    public SupportTicket create(SupportTicket ticket, AuthContext auth) {
        // The organization comes from the session, never from the body; legacyId is only written by the copy script.
        String tenant = tenantOf(auth);
        ticket.setId(null); // Creation must not overwrite an existing ticket through a client-supplied id.
        ticket.setTenantId(StringUtils.hasText(tenant) ? tenant : null);
        ticket.setLegacyId(null);
        ticket.setTicketReference(ticket.getTicketReference() != null
                ? ticket.getTicketReference()
                : "TKT-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        return ticketRepository.save(ticket);
    }

    public SupportTicket resolve(String id, String notes, AuthContext auth) {
        SupportTicket ticket = findForStaff(id, auth);
        ticket.setStatus(SupportTicketStatus.RESOLVED);
        ticket.setResolutionNotes(notes);
        ticket.setResolvedBy(auth.getUserId());
        ticket.setResolvedAt(Instant.now());
        SupportTicket saved = ticketRepository.save(ticket);
        auditService.log(auth.getUserId(), auth.getRole(), "ticket.resolve", "SupportTicket", id, null, null, true, null, null, null);
        return saved;
    }

    /**
     * Agent believes a ticket is resolved -- instead of flipping straight to RESOLVED, parks it
     * at PENDING_USER (reusing that existing enum value to mean "awaiting confirmation") and
     * starts a Rider_WorkflowService review on the same generic-review process the onboarding
     * flow uses. The ticket only reaches RESOLVED once a supervisor confirms via
     * /admin/support/reviews/{ticketId}/confirm and the /internal/workflow-callback round-trip
     * lands (see {@link #applyWorkflowDecision}).
     */
    public SupportTicket requestResolutionReview(String id, String resolutionNotes, AuthContext auth) {
        SupportTicket ticket = findForStaff(id, auth);
        ticket.setStatus(SupportTicketStatus.PENDING_USER);
        ticket.setResolutionNotes(resolutionNotes);
        SupportTicket saved = ticketRepository.save(ticket);

        String callbackUrl = selfUrl + SupportConstants.WORKFLOW_CALLBACK_PATH;
        Map<String, Object> variables = Map.of(
                "ticketId", saved.getId(),
                "ticketReference", saved.getTicketReference() != null ? saved.getTicketReference() : "",
                "resolutionNotes", resolutionNotes != null ? resolutionNotes : "");
        String instanceId = workflowServiceClient.startReview(SupportConstants.SUBJECT_TYPE, saved.getId(), SupportConstants.REVIEW_PROCESS_KEY, callbackUrl, variables);

        saved.setWorkflowInstanceId(instanceId);
        SupportTicket withInstance = ticketRepository.save(saved);
        auditService.log(auth.getUserId(), auth.getRole(), "ticket.request_resolution_review", "SupportTicket", id, null, null, true, null, null, null);
        return withInstance;
    }

    public void applyWorkflowDecision(String ticketId, String decision, String reason) {
        applyWorkflowDecision(ticketId, null, decision, reason);
    }

    /**
     * Applied from InternalWorkflowCallbackController when Rider_WorkflowService's
     * generic-review process for this ticket completes. APPROVED -> RESOLVED; REJECTED -> back
     * to IN_PROGRESS (never RESOLVED), with the supervisor's reason appended to resolutionNotes.
     *
     * <p>Idempotent: Workflow delivers each decision at least once (it retries until it gets a 2xx), so the same decision
     * can arrive repeatedly. An approval of a ticket that is already RESOLVED changes nothing; a rejection is applied only
     * while the ticket is still waiting for confirmation (PENDING_USER), so a repeat cannot append the reason again or
     * reopen a ticket someone has since resolved; and a decision from an earlier review of the ticket (a different
     * {@code instanceId} than the one the ticket now waits on) is ignored.
     */
    public void applyWorkflowDecision(String ticketId, String instanceId, String decision, String reason) {
        SupportTicket ticket = ticketRepository.findByIdOrThrow(ticketId);
        if (StringUtils.hasText(instanceId) && StringUtils.hasText(ticket.getWorkflowInstanceId())
                && !instanceId.equals(ticket.getWorkflowInstanceId())) {
            return;
        }
        if ("APPROVED".equalsIgnoreCase(decision)) {
            if (ticket.getStatus() == SupportTicketStatus.RESOLVED) {
                return;
            }
            ticket.setStatus(SupportTicketStatus.RESOLVED);
            ticket.setResolvedAt(Instant.now());
        } else if ("REJECTED".equalsIgnoreCase(decision)) {
            if (ticket.getStatus() != SupportTicketStatus.PENDING_USER) {
                return;
            }
            ticket.setStatus(SupportTicketStatus.IN_PROGRESS);
            if (StringUtils.hasText(reason)) {
                String existing = ticket.getResolutionNotes();
                ticket.setResolutionNotes(StringUtils.hasText(existing) ? existing + " | Reopened: " + reason : "Reopened: " + reason);
            }
        }
        ticketRepository.save(ticket);
    }

    /** Escalates the ticket; the escalation note is an internal staff note (never shown to the requester). */
    public SupportTicket escalate(String id, String notes, AuthContext auth) {
        SupportTicket ticket = findForStaff(id, auth);
        ticket.setStatus(SupportTicketStatus.ESCALATED);
        if (ticket.getMessages() == null) ticket.setMessages(new ArrayList<>());
        TicketMessage message = staffMessage(notes, true, auth);
        ticket.getMessages().add(message);
        return ticketRepository.save(ticket);
    }

    public Map<String, Object> getSlaReport() {
        String tenant = TenantAccess.currentTenantFilter();
        long open = store.count(SupportTicket.class,
                TenantAccess.filter(DocQuery.all().ne("status", SupportTicketStatus.RESOLVED), tenant));
        long breached = store.count(SupportTicket.class, TenantAccess.filter(DocQuery.where("slaBreach", true), tenant));
        return Map.of(
                "total_open", open,
                "sla_breached", breached,
                "average_resolution_time_hrs", 0,
                "total_resolved_today", 0
        );
    }

    /**
     * Staff message on a ticket. An internal note is stored for staff only. A visible reply marks the ticket unread for
     * the requester, moves {@code lastMessageAt} and, for a ticket a customer or driver opened, notifies them through
     * NMS (best effort: a notification failure never fails the reply).
     */
    public SupportTicket addMessage(String id, String text, boolean internal, AuthContext auth) {
        SupportTicket ticket = findForStaff(id, auth);
        if (ticket.getMessages() == null) ticket.setMessages(new ArrayList<>());
        TicketMessage message = staffMessage(text, internal, auth);
        ticket.getMessages().add(message);
        if (!internal) {
            ticket.setLastMessageAt(message.getSentAt());
            ticket.setUnreadForRequester(true);
            ticket.setUnreadForStaff(false);
        }
        SupportTicket saved = ticketRepository.save(ticket);
        if (!internal && StringUtils.hasText(saved.getRequesterId())) {
            replyNotifier.notifyReply(saved, message, auth == null ? null : auth.getUserId());
        }
        return saved;
    }

    /** A ticket staff may work on: its organization must match; legacy unowned tickets belong to default. */
    private SupportTicket findForStaff(String id, AuthContext auth) {
        SupportTicket ticket = ticketRepository.findByIdOrThrow(id);
        String tenant = tenantOf(auth);
        if (!TenantAccess.allows(tenant, ticket.getTenantId())) {
            throw riderException.notFound(SupportTicket.class.getSimpleName());
        }
        return ticket;
    }

    private static String tenantOf(AuthContext auth) {
        return TenantAccess.tenantFilter(auth);
    }

    private TicketMessage staffMessage(String text, boolean internal, AuthContext auth) {
        TicketMessage message = new TicketMessage();
        message.setId(UUID.randomUUID().toString());
        message.setMessageText(text);
        message.setSenderId(auth == null ? null : auth.getUserId());
        message.setSenderType(HelpdeskConstants.STAFF_SENDER_TYPE);
        message.setSender(MessageSender.SUPPORT);
        message.setSenderName(auth == null ? null : auth.getFullName());
        message.setInternal(internal);
        message.setSentAt(clock.instant());
        return message;
    }

    public RefundRequest initiateRefund(RefundRequest refund, AuthContext auth) {
        refund.setStatus("PENDING");
        RefundRequest saved = store.save(refund);
        auditService.log(auth.getUserId(), auth.getRole(), "refund.initiate", "RefundRequest", saved.getId(), null, null, true, null, null, null);
        return saved;
    }
}
