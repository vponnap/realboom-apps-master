package com.rider.admin.support.service;

import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.support.HelpdeskConstants;
import com.rider.admin.support.dto.HelpdeskMessageResponse;
import com.rider.admin.support.dto.HelpdeskTicketCreateRequest;
import com.rider.admin.support.dto.HelpdeskTicketPage;
import com.rider.admin.support.dto.HelpdeskTicketResponse;
import com.rider.admin.support.model.MessageSender;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.model.TicketCategory;
import com.rider.admin.support.model.TicketMessage;
import com.rider.admin.support.repository.SupportTicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Self-service side of the support tickets: a customer or driver opens tickets, lists and reads their own, and talks
 * with support in the ticket's thread. A requester only ever reaches tickets whose {@code requesterId} and
 * {@code tenantId} are their own; anything else is a 404, the same as a missing ticket. Internal staff notes are never
 * returned. Staff work the same tickets through {@link SupportService}.
 */
@Service
@RequiredArgsConstructor
public class HelpdeskService {

    private final SupportTicketRepository tickets;
    private final Clock clock;

    /** Opens a ticket with the requester's first message. */
    public HelpdeskTicketResponse create(HelpdeskRequester requester, HelpdeskTicketCreateRequest request) {
        Instant now = clock.instant();
        TicketCategory category = TicketCategory.valueOf(request.category());

        SupportTicket ticket = new SupportTicket();
        ticket.setTicketReference(HelpdeskConstants.TICKET_REFERENCE_PREFIX + UUID.randomUUID().toString()
                .replace("-", "").substring(0, HelpdeskConstants.TICKET_REFERENCE_LENGTH).toUpperCase(Locale.ROOT));
        ticket.setTenantId(requester.tenantId());
        ticket.setRequesterId(requester.userId());
        ticket.setRequesterType(requester.type());
        ticket.setRaisedById(requester.userId());
        ticket.setRaisedByType(requester.type().raisedByType());
        ticket.setSubject(request.subject().trim());
        ticket.setCategory(category);
        ticket.setIssueType(category.name());
        ticket.setRelatedRideId(StringUtils.hasText(request.rideId()) ? request.rideId().trim() : null);
        ticket.setStatus(SupportTicketStatus.OPEN);
        List<TicketMessage> messages = new ArrayList<>();
        messages.add(requesterMessage(requester, request.message(), now));
        ticket.setMessages(messages);
        ticket.setLastMessageAt(now);
        ticket.setUnreadForStaff(true);
        ticket.setUnreadForRequester(false);
        ticket.setCreatedAt(now);
        ticket.setUpdatedAt(now);
        return HelpdeskTicketMapper.toTicket(tickets.save(ticket));
    }

    /** The requester's tickets in the session organization, newest first; size is capped at 50. */
    public HelpdeskTicketPage list(HelpdeskRequester requester, int page, int size) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(HelpdeskConstants.MAX_PAGE_SIZE, Math.max(1, size));
        Sort newestFirst = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        Page<SupportTicket> result = tickets.findByRequester(requester.tenantId(), requester.userId(),
                PageRequest.of(safePage, safeSize, newestFirst));
        return new HelpdeskTicketPage(result.getContent().stream().map(HelpdeskTicketMapper::toTicket).toList(),
                safePage, safeSize, result.getTotalElements());
    }

    public HelpdeskTicketResponse get(HelpdeskRequester requester, String ticketId) {
        return HelpdeskTicketMapper.toTicket(owned(requester, ticketId));
    }

    /** The visible thread, oldest first. Reading it clears the ticket's unread mark for the requester. */
    public List<HelpdeskMessageResponse> messages(HelpdeskRequester requester, String ticketId) {
        SupportTicket ticket = owned(requester, ticketId);
        List<HelpdeskMessageResponse> visible = HelpdeskTicketMapper.toVisibleMessages(ticket);
        if (ticket.isUnreadForRequester()) {
            ticket.setUnreadForRequester(false);
            tickets.save(ticket);
        }
        return visible;
    }

    /**
     * Adds the requester's reply and hands the ticket back to support: unread for staff, and a RESOLVED ticket is
     * reopened (IN_PROGRESS when someone is assigned, else OPEN). A CLOSED ticket refuses replies (409 TICKET_CLOSED).
     */
    public HelpdeskMessageResponse reply(HelpdeskRequester requester, String ticketId, String body) {
        SupportTicket ticket = owned(requester, ticketId);
        if (ticket.getStatus() == SupportTicketStatus.CLOSED) {
            throw new riderException("This ticket is closed; open a new ticket instead",
                    HttpStatus.CONFLICT, HelpdeskConstants.TICKET_CLOSED);
        }
        Instant now = clock.instant();
        TicketMessage message = requesterMessage(requester, body, now);
        if (ticket.getMessages() == null) {
            ticket.setMessages(new ArrayList<>());
        }
        ticket.getMessages().add(message);
        ticket.setLastMessageAt(now);
        ticket.setUnreadForStaff(true);
        if (ticket.getStatus() == SupportTicketStatus.RESOLVED) {
            ticket.setStatus(StringUtils.hasText(ticket.getAssignedTo())
                    ? SupportTicketStatus.IN_PROGRESS : SupportTicketStatus.OPEN);
        }
        SupportTicket saved = tickets.save(ticket);
        return HelpdeskTicketMapper.toMessage(saved.getId(), saved.getMessages().size() - 1, message);
    }

    /** The ticket when it is the requester's own in the session organization; otherwise 404 (never 403). */
    private SupportTicket owned(HelpdeskRequester requester, String ticketId) {
        return tickets.findById(ticketId)
                .filter(t -> requester.userId().equals(t.getRequesterId()))
                .filter(t -> requester.tenantId().equals(t.getTenantId()))
                .orElseThrow(() -> riderException.notFound(HelpdeskConstants.TICKET_RESOURCE));
    }

    private static TicketMessage requesterMessage(HelpdeskRequester requester, String body, Instant now) {
        TicketMessage message = new TicketMessage();
        message.setId(UUID.randomUUID().toString());
        message.setSenderId(requester.userId());
        message.setSenderType(requester.type().name());
        message.setSender(MessageSender.REQUESTER);
        message.setSenderName(requester.name());
        message.setMessageText(body.trim());
        message.setInternal(false);
        message.setSentAt(now);
        return message;
    }
}
