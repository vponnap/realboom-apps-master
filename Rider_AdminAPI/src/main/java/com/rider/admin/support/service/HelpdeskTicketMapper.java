package com.rider.admin.support.service;

import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.support.HelpdeskConstants;
import com.rider.admin.support.dto.HelpdeskMessageResponse;
import com.rider.admin.support.dto.HelpdeskTicketResponse;
import com.rider.admin.support.model.MessageSender;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.model.TicketMessage;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/** Maps stored tickets and messages to what a requester may see; internal staff notes are dropped here. */
public final class HelpdeskTicketMapper {

    private HelpdeskTicketMapper() {
    }

    public static HelpdeskTicketResponse toTicket(SupportTicket ticket) {
        return new HelpdeskTicketResponse(
                ticket.getId(),
                ticket.getSubject(),
                ticket.getCategory() == null ? null : ticket.getCategory().name(),
                requesterStatus(ticket.getStatus()).name(),
                ticket.getRelatedRideId(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                ticket.getLastMessageAt(),
                ticket.isUnreadForRequester());
    }

    /** The visible thread, oldest first; internal notes never appear. */
    public static List<HelpdeskMessageResponse> toVisibleMessages(SupportTicket ticket) {
        List<HelpdeskMessageResponse> out = new ArrayList<>();
        List<TicketMessage> messages = ticket.getMessages() == null ? List.of() : ticket.getMessages();
        for (int i = 0; i < messages.size(); i++) {
            TicketMessage message = messages.get(i);
            if (!message.isInternal()) {
                out.add(toMessage(ticket.getId(), i, message));
            }
        }
        return out;
    }

    /** One message; {@code index} gives old messages without a stored id a stable one. */
    public static HelpdeskMessageResponse toMessage(String ticketId, int index, TicketMessage message) {
        MessageSender sender = senderOf(message);
        String name = message.getSenderName();
        if (sender == MessageSender.SUPPORT && !StringUtils.hasText(name)) {
            name = HelpdeskConstants.SUPPORT_SENDER_NAME;
        }
        String id = StringUtils.hasText(message.getId()) ? message.getId() : ticketId + "-" + index;
        return new HelpdeskMessageResponse(id, sender.name(), name, message.getMessageText(), message.getSentAt());
    }

    /** Stored side, or for old messages: staff (ADMIN) is SUPPORT, anyone else is the requester. */
    public static MessageSender senderOf(TicketMessage message) {
        if (message.getSender() != null) {
            return message.getSender();
        }
        return HelpdeskConstants.STAFF_SENDER_TYPE.equalsIgnoreCase(message.getSenderType())
                ? MessageSender.SUPPORT : MessageSender.REQUESTER;
    }

    /** Staff-side states (waiting for confirmation, escalated) read as IN_PROGRESS to the requester. */
    public static SupportTicketStatus requesterStatus(SupportTicketStatus status) {
        if (status == null) {
            return SupportTicketStatus.OPEN;
        }
        return switch (status) {
            case OPEN, IN_PROGRESS, RESOLVED, CLOSED -> status;
            case PENDING_USER, ESCALATED -> SupportTicketStatus.IN_PROGRESS;
        };
    }
}
