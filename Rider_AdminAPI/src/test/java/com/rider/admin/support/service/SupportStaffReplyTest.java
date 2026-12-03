package com.rider.admin.support.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.CorrelationIdPropagation;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.integration.nms.NmsNotifyClient;
import com.rider.admin.integration.uam.UamServiceTokenProvider;
import com.rider.admin.integration.workflow.WorkflowServiceClient;
import com.rider.admin.shared.enums.SupportTicketStatus;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.support.dto.HelpdeskMessageResponse;
import com.rider.admin.support.model.MessageSender;
import com.rider.admin.support.model.RequesterType;
import com.rider.admin.support.model.SupportTicket;
import com.rider.admin.testsupport.StubWebClient;
import com.rider.admin.testsupport.StubWebClient.Reply;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Staff side on tickets requesters opened: replies notify through NMS, notes stay internal, organizations stay apart. */
class SupportStaffReplyTest {

    private static final Instant NOW = Instant.parse("2026-11-04T10:00:00Z");
    private static final AuthContext AGENT = new AuthContext("agent-1", "SUPPORT", "org-a", List.of("SUPPORT"), "Priya");
    private static final AuthContext OTHER_ORG_AGENT = new AuthContext("agent-2", "SUPPORT", "org-b", List.of("SUPPORT"), null);
    private static final ObjectMapper JSON = new ObjectMapper();

    private InMemorySupportTicketRepository repo;
    private UamServiceTokenProvider tokens;

    @BeforeEach
    void setUp() {
        repo = new InMemorySupportTicketRepository();
        tokens = mock(UamServiceTokenProvider.class);
        when(tokens.mintServiceToken()).thenReturn("svc-token");
    }

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    private SupportService service(StubWebClient nms) {
        SupportReplyNotifier notifier = new SupportReplyNotifier(new NmsNotifyClient(nms.client(), tokens, StubWebClient.callers()));
        return new SupportService(repo, mock(DocumentStore.class), mock(AuditService.class), mock(WorkflowServiceClient.class),
                notifier, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private SupportTicket requesterTicket(String tenant) {
        SupportTicket t = new SupportTicket();
        t.setTicketReference("TKT-1");
        t.setSubject("Lost phone");
        t.setTenantId(tenant);
        t.setRequesterId("cust-1");
        t.setRequesterType(RequesterType.CUSTOMER);
        t.setStatus(SupportTicketStatus.OPEN);
        t.setUnreadForStaff(true);
        t.setMessages(new ArrayList<>());
        return repo.save(t);
    }

    @Test
    void staffReplyMarksUnreadAndNotifiesTheRequesterWithTheOrigin() throws Exception {
        MDC.put(CorrelationIdPropagation.MDC_KEY, "corr-7");
        StubWebClient nms = StubWebClient.always(Reply.ok("{\"success\":true,\"responseObject\":[]}"));
        SupportTicket ticket = requesterTicket("org-a");

        SupportTicket saved = service(nms).addMessage(ticket.getId(), "Found it, call us", false, AGENT);

        assertThat(saved.isUnreadForRequester()).isTrue();
        assertThat(saved.isUnreadForStaff()).isFalse();
        assertThat(saved.getLastMessageAt()).isEqualTo(NOW);
        assertThat(saved.getMessages()).singleElement().satisfies(m -> {
            assertThat(m.getSender()).isEqualTo(MessageSender.SUPPORT);
            assertThat(m.getSenderName()).isEqualTo("Priya");
            assertThat(m.isInternal()).isFalse();
        });

        assertThat(nms.seen()).hasSize(1);
        ClientRequest request = nms.seen().get(0);
        assertThat(nms.last()).isEqualTo("POST /api/v1/nms/notify");
        assertThat(request.headers().getFirst("Authorization")).isEqualTo("Bearer svc-token");
        assertThat(request.headers().getFirst("X-Source-Service")).isEqualTo("rider-admin");
        JsonNode body = JSON.readTree(nms.bodyOf(request));
        JsonNode payload = body.path("requestObject");
        String messageId = ticket.getId() + ":" + saved.getMessages().get(0).getId();
        assertThat(body.path("messageID").asText()).isEqualTo(messageId);
        assertThat(payload.path("messageId").asText()).isEqualTo(messageId);
        assertThat(payload.path("sourceService").asText()).isEqualTo("rider-admin");
        assertThat(payload.path("event").asText()).isEqualTo("SUPPORT_TICKET_REPLY");
        assertThat(payload.path("eventCode").asText()).isEqualTo("SUPPORT_TICKET_REPLY");
        assertThat(payload.path("entityType").asText()).isEqualTo("SUPPORT_TICKET");
        assertThat(payload.path("entityId").asText()).isEqualTo(ticket.getId());
        assertThat(payload.path("triggeringUserId").asText()).isEqualTo("agent-1");
        assertThat(payload.path("tenantId").asText()).isEqualTo("org-a");
        assertThat(payload.path("correlationId").asText()).isEqualTo("corr-7");
        assertThat(payload.path("userIds").get(0).asText()).isEqualTo("cust-1");
        assertThat(payload.path("variables").path("ticketReference").asText()).isEqualTo("TKT-1");
        assertThat(payload.path("variables").path("subject").asText()).isEqualTo("Lost phone");
    }

    @Test
    void nmsDownOrRefusingNeverFailsTheReply() {
        for (StubWebClient nms : List.of(
                StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE)),
                StubWebClient.always(Reply.status(HttpStatus.UNAUTHORIZED)),
                StubWebClient.always(Reply.ok("{\"success\":false,\"message\":\"All channels failed\"}")))) {
            SupportTicket ticket = requesterTicket("org-a");
            SupportTicket saved = service(nms).addMessage(ticket.getId(), "reply", false, AGENT);
            assertThat(saved.getMessages()).hasSize(1);
            assertThat(saved.isUnreadForRequester()).isTrue();
            assertThat(repo.rows.get(ticket.getId()).getMessages()).hasSize(1);
            assertThat(nms.seen()).isNotEmpty();
        }
    }

    @Test
    void internalNotesStayHiddenAndNotifyNobody() {
        StubWebClient nms = StubWebClient.always(Reply.ok("{\"success\":true}"));
        SupportTicket ticket = requesterTicket("org-a");

        SupportTicket saved = service(nms).addMessage(ticket.getId(), "check refund history", true, AGENT);

        assertThat(saved.getMessages().get(0).isInternal()).isTrue();
        assertThat(saved.isUnreadForRequester()).isFalse();
        assertThat(saved.getLastMessageAt()).isNull();
        assertThat(nms.seen()).isEmpty();
        HelpdeskRequester asha = new HelpdeskRequester("cust-1", RequesterType.CUSTOMER, "org-a", null);
        List<HelpdeskMessageResponse> visible = new HelpdeskService(repo, Clock.fixed(NOW, ZoneOffset.UTC))
                .messages(asha, ticket.getId());
        assertThat(visible).isEmpty();
    }

    @Test
    void staffTicketsWithoutRequesterAreNotNotified() {
        StubWebClient nms = StubWebClient.always(Reply.ok("{\"success\":true}"));
        SupportTicket staffTicket = new SupportTicket();
        staffTicket.setTenantId(AGENT.getTenantId());
        repo.save(staffTicket);
        service(nms).addMessage(staffTicket.getId(), "note", false, AGENT);
        assertThat(nms.seen()).isEmpty();
        SupportReplyNotifier notifier = new SupportReplyNotifier(new NmsNotifyClient(nms.client(), tokens, StubWebClient.callers()));
        assertThat(notifier.notifyReply(staffTicket, new com.rider.admin.support.model.TicketMessage(), "a")).isFalse();
    }

    @Test
    void staffOfAnotherOrganizationCannotSeeOrWorkTheTicketButLegacyTicketsStayVisible() {
        StubWebClient nms = StubWebClient.always(Reply.ok("{\"success\":true}"));
        SupportService service = service(nms);
        SupportTicket orgA = requesterTicket("org-a");
        SupportTicket legacy = requesterTicket(null);

        assertThat(service.findById(orgA.getId(), AGENT)).isSameAs(orgA);
        for (Runnable call : List.<Runnable>of(
                () -> service.findById(orgA.getId(), OTHER_ORG_AGENT),
                () -> service.addMessage(orgA.getId(), "x", false, OTHER_ORG_AGENT),
                () -> service.assign(orgA.getId(), "agent-2", OTHER_ORG_AGENT),
                () -> service.escalate(orgA.getId(), "x", OTHER_ORG_AGENT))) {
            assertThatThrownBy(call::run).isInstanceOfSatisfying(riderException.class,
                    e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        }
        assertThatThrownBy(() -> service.findById(legacy.getId(), OTHER_ORG_AGENT))
                .isInstanceOfSatisfying(riderException.class, e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        AuthContext platform = new AuthContext("platform-agent", "SUPPORT", "default", List.of("SUPPORT"), null);
        assertThat(service.findById(legacy.getId(), platform)).isSameAs(legacy);
        assertThat(service.findAll(null, null, 0, 20, platform).getContent()).containsExactly(legacy);
        assertThatThrownBy(() -> service.assign(legacy.getId(), "agent-2", AGENT)).isInstanceOf(riderException.class);
        AuthContext noOrganization = new AuthContext("agent", "SUPPORT");
        assertThat(service.findAll(null, null, 0, 20, noOrganization).getContent()).containsExactly(legacy);
        assertThatThrownBy(() -> service.findById(orgA.getId(), noOrganization)).isInstanceOf(riderException.class);
        assertThat(service.findById(orgA.getId(), new AuthContext("svc", "SERVICE"))).isSameAs(orgA);

        assertThat(service.findAll(null, null, 0, 20, OTHER_ORG_AGENT).getContent()).isEmpty();
        assertThat(service.findAll(null, null, 0, 20, AGENT).getContent()).containsExactly(orgA);
        assertThat(nms.seen()).isEmpty();
    }

    @Test
    void staffCreatedTicketsTakeTheSessionOrganization() {
        SupportTicket body = new SupportTicket();
        body.setId("another-organizations-ticket");
        body.setTenantId("org-b");
        body.setLegacyId("forged");
        SupportTicket created = service(StubWebClient.always(Reply.ok("{}"))).create(body, AGENT);
        assertThat(created.getId()).isNotEqualTo("another-organizations-ticket");
        assertThat(created.getTenantId()).isEqualTo("org-a");
        assertThat(created.getLegacyId()).isNull();
    }
}
