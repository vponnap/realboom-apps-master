package com.rider.admin.support.service;

import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.support.dto.HelpdeskMessageResponse;
import com.rider.admin.support.dto.HelpdeskTicketResponse;
import com.rider.admin.support.model.MessageSender;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.model.TicketMessage;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** What a requester sees of a stored ticket. */
class HelpdeskTicketMapperTest {

    @Test
    void staffSideStatesReadAsInProgressAndMissingStatusAsOpen() {
        assertThat(HelpdeskTicketMapper.requesterStatus(SupportTicketStatus.PENDING_USER)).isEqualTo(SupportTicketStatus.IN_PROGRESS);
        assertThat(HelpdeskTicketMapper.requesterStatus(SupportTicketStatus.ESCALATED)).isEqualTo(SupportTicketStatus.IN_PROGRESS);
        assertThat(HelpdeskTicketMapper.requesterStatus(SupportTicketStatus.RESOLVED)).isEqualTo(SupportTicketStatus.RESOLVED);
        assertThat(HelpdeskTicketMapper.requesterStatus(SupportTicketStatus.CLOSED)).isEqualTo(SupportTicketStatus.CLOSED);
        assertThat(HelpdeskTicketMapper.requesterStatus(null)).isEqualTo(SupportTicketStatus.OPEN);
    }

    @Test
    void ticketWithoutCategoryOrMessagesMapsSafely() {
        SupportTicket t = new SupportTicket();
        t.setId("t1");
        t.setStatus(SupportTicketStatus.ESCALATED);
        HelpdeskTicketResponse r = HelpdeskTicketMapper.toTicket(t);
        assertThat(r.category()).isNull();
        assertThat(r.status()).isEqualTo("IN_PROGRESS");
        t.setMessages(null);
        assertThat(HelpdeskTicketMapper.toVisibleMessages(t)).isEmpty();
    }

    @Test
    void senderComesFromTheStoredSideOrFromTheOldSenderType() {
        TicketMessage stored = new TicketMessage();
        stored.setSender(MessageSender.SUPPORT);
        stored.setSenderType("CUSTOMER");
        assertThat(HelpdeskTicketMapper.senderOf(stored)).isEqualTo(MessageSender.SUPPORT);

        TicketMessage oldStaff = new TicketMessage();
        oldStaff.setSenderType("admin");
        assertThat(HelpdeskTicketMapper.senderOf(oldStaff)).isEqualTo(MessageSender.SUPPORT);

        TicketMessage oldUser = new TicketMessage();
        oldUser.setSenderType("USER");
        assertThat(HelpdeskTicketMapper.senderOf(oldUser)).isEqualTo(MessageSender.REQUESTER);
    }

    @Test
    void storedIdAndNameAreKept() {
        TicketMessage m = new TicketMessage();
        m.setId("m-9");
        m.setSender(MessageSender.SUPPORT);
        m.setSenderName("Priya");
        m.setMessageText("Done");
        HelpdeskMessageResponse r = HelpdeskTicketMapper.toMessage("t1", 4, m);
        assertThat(r.id()).isEqualTo("m-9");
        assertThat(r.senderName()).isEqualTo("Priya");
        assertThat(r.body()).isEqualTo("Done");

        TicketMessage requester = new TicketMessage();
        requester.setSender(MessageSender.REQUESTER);
        assertThat(HelpdeskTicketMapper.toMessage("t1", 0, requester).senderName()).isNull();
    }
}
