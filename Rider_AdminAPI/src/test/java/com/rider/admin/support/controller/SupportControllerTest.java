package com.rider.admin.support.controller;

import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.support.model.TicketMessage;
import com.rider.admin.support.service.SupportService;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Staff ticket endpoints: the session reaches the service (organization scoping) and replies carry the internal flag. */
class SupportControllerTest {

    private static final AuthContext AGENT = new AuthContext("agent-1", "SUPPORT", "org-a", List.of("SUPPORT"), "Priya");

    private final SupportService service = mock(SupportService.class);
    private final SupportController controller = new SupportController(service);

    @Test
    void listAndDetailPassTheSessionAndDetailIncludesTheWholeThread() {
        PageResponse<SupportTicket> page = new PageResponse<>();
        when(service.findAll(isNull(), isNull(), anyInt(), anyInt(), org.mockito.ArgumentMatchers.eq(AGENT))).thenReturn(page);
        SupportTicket ticket = new SupportTicket();
        TicketMessage note = new TicketMessage();
        note.setInternal(true);
        ticket.setMessages(List.of(note));
        when(service.findById("t1", AGENT)).thenReturn(ticket);

        assertThat(controller.list(null, null, 0, 20, AGENT).getBody().getData()).isSameAs(page);
        Object detail = controller.get("t1", AGENT).getBody().getData();
        assertThat(detail).isEqualTo(Map.of("ticket", ticket, "messages", List.of(note)));

        ticket.setMessages(null);
        assertThat(((Map<?, ?>) controller.get("t1", AGENT).getBody().getData()).get("messages")).isEqualTo(List.of());
    }

    @Test
    void replyReadsTextAndInternalFlag() {
        SupportTicket saved = new SupportTicket();
        when(service.addMessage("t1", "hello", false, AGENT)).thenReturn(saved);
        when(service.addMessage("t1", "note", true, AGENT)).thenReturn(saved);
        when(service.addMessage("t1", "snake", false, AGENT)).thenReturn(saved);

        ResponseObject visible = controller.addMessage("t1", Map.of("messageText", "hello"), AGENT).getBody();
        controller.addMessage("t1", Map.of("messageText", "note", "internal", true), AGENT);
        controller.addMessage("t1", Map.of("message_text", "snake", "internal", "false"), AGENT);

        assertThat(visible.isStatus()).isTrue();
        assertThat(visible.getData()).isSameAs(saved);
        verify(service).addMessage("t1", "hello", false, AGENT);
        verify(service).addMessage("t1", "note", true, AGENT);
        verify(service).addMessage("t1", "snake", false, AGENT);
    }
}
