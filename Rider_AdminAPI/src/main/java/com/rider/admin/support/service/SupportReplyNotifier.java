package com.rider.admin.support.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.CorrelationIdPropagation;
import com.rider.admin.integration.nms.NmsNotificationRequest;
import com.rider.admin.integration.nms.NmsNotifyClient;
import com.rider.admin.support.HelpdeskConstants;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.model.TicketMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Tells the requester of a ticket that support replied (NMS event {@code SUPPORT_TICKET_REPLY}, origin
 * {@code rider-admin}, entity {@code SUPPORT_TICKET}). Best effort: the reply is already stored and the ticket is
 * marked unread for the requester, so a failed notification is logged and never fails the reply.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SupportReplyNotifier {

    private final NmsNotifyClient nms;

    /** Sends the notification; returns whether NMS accepted it. Never throws. */
    public boolean notifyReply(SupportTicket ticket, TicketMessage reply, String staffUserId) {
        if (!StringUtils.hasText(ticket.getRequesterId())) {
            return false;
        }
        NmsNotificationRequest request = new NmsNotificationRequest(
                ticket.getId() + ":" + reply.getId(),
                correlationId(),
                HelpdeskConstants.NMS_SOURCE_SERVICE,
                HelpdeskConstants.REPLY_EVENT,
                staffUserId,
                HelpdeskConstants.ENTITY_TYPE,
                ticket.getId(),
                ticket.getTenantId(),
                HelpdeskConstants.REPLY_EVENT,
                Map.of(HelpdeskConstants.VAR_TICKET_ID, ticket.getId(),
                        HelpdeskConstants.VAR_TICKET_REFERENCE, nullToEmpty(ticket.getTicketReference()),
                        HelpdeskConstants.VAR_SUBJECT, nullToEmpty(ticket.getSubject())),
                List.of(ticket.getRequesterId()));
        try {
            JsonNode answer = nms.notify(request);
            boolean accepted = answer != null && answer.path("success").asBoolean(false);
            if (!accepted) {
                log.warn("NMS did not deliver the support reply notification for ticket {} (no channel succeeded)", ticket.getId());
            }
            return accepted;
        } catch (RuntimeException e) {
            // Boundary of a best-effort side effect: the reply itself is saved; log with context and carry on.
            log.warn("Support reply notification for ticket {} failed: {}", ticket.getId(), e.getMessage());
            return false;
        }
    }

    private static String correlationId() {
        String id = MDC.get(CorrelationIdPropagation.MDC_KEY);
        return StringUtils.hasText(id) ? id : UUID.randomUUID().toString();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
