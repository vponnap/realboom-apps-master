package com.rider.admin.notification.service;

import com.rider.admin.integration.uam.UamServiceTokenProvider;
import com.rider.admin.notification.dto.BroadcastRecord;
import com.rider.admin.notification.dto.BroadcastSendRequest;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.testsupport.StubWebClient;
import com.rider.admin.testsupport.StubWebClient.Reply;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Broadcast screen proxy over NMS: audience/channel mapping, template encoding and failure handling. */
class NotificationProxyServiceTest {

    private static final String BROADCAST = "{\"id\":\"b1\",\"title\":\"Hi\",\"message\":\"m\",\"segment\":\"DRIVERS\","
            + "\"city\":\"Pune\",\"channels\":[\"FCM_PUSH\",\"SMS\"],\"status\":\"PENDING\",\"scheduledAt\":\"2026-07-01T10:00:00Z\","
            + "\"createdAt\":\"2026-06-01T10:00:00Z\"}";
    private static final String ONE = "{\"success\":true,\"responseObject\":" + BROADCAST + "}";

    private UamServiceTokenProvider tokens;

    @BeforeEach
    void setUp() {
        tokens = mock(UamServiceTokenProvider.class);
        when(tokens.mintServiceToken()).thenReturn("tok");
    }

    private NotificationProxyService service(StubWebClient stub) {
        return new NotificationProxyService(stub.client(), tokens, StubWebClient.callers(),
                Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC));
    }

    private static BroadcastSendRequest send(String audience, String... channels) {
        BroadcastSendRequest r = new BroadcastSendRequest();
        r.setTitle("T");
        r.setMessage(null);
        r.setTargetAudience(audience);
        r.setChannels(List.of(channels));
        return r;
    }

    @Test
    void listMapsPendingToScheduledAndPaginates() {
        String page = "{\"success\":true,\"responseObject\":{\"content\":[" + BROADCAST + ",{\"id\":\"b2\",\"status\":\"SENT\"}],"
                + "\"totalElements\":30,\"number\":2,\"size\":2}}";

        PageResponse<BroadcastRecord> result = service(StubWebClient.always(Reply.ok(page))).list(2, 2);

        assertThat(result.getTotalElements()).isEqualTo(30);
        assertThat(result.getContent()).extracting(BroadcastRecord::getStatus).containsExactly("SCHEDULED", "SENT");
        assertThat(result.getContent().get(0).getChannels()).containsExactly("FCM_PUSH", "SMS");
        assertThat(result.getContent().get(0).getScheduledAt()).isEqualTo(Instant.parse("2026-07-01T10:00:00Z"));
        assertThat(result.getContent().get(1).getStatus()).isEqualTo("SENT");
    }

    @Test
    void byIdReadsOneBroadcast() {
        StubWebClient stub = StubWebClient.always(Reply.ok(ONE));
        BroadcastRecord r = service(stub).byId("b1");
        assertThat(r.getId()).isEqualTo("b1");
        assertThat(r.getTargetCity()).isEqualTo("Pune");
        assertThat(stub.last()).isEqualTo("GET /api/v1/nms/broadcasts/b1");
    }

    @Test
    void sendMapsPushToFcmAndPostsOnce() {
        StubWebClient stub = StubWebClient.always(Reply.ok(ONE));
        BroadcastSendRequest req = send("drivers", "push", "sms", "in_app", "email", "whatsapp");
        req.setScheduledAt(Instant.parse("2026-07-01T10:00:00Z"));

        BroadcastRecord r = service(stub).send(req);

        assertThat(r.getId()).isEqualTo("b1");
        assertThat(stub.seen()).hasSize(1);
        assertThat(stub.last()).isEqualTo("POST /api/v1/nms/broadcasts");
        String body = stub.bodyOf(stub.seen().get(0));
        assertThat(body).contains("\"segment\":\"DRIVERS\"").contains("FCM_PUSH", "SMS", "IN_APP", "EMAIL", "WHATSAPP")
                .contains("\"message\":\"\"").contains("scheduledAt\":\"2026-07-01T10:00");
    }

    @Test
    void sendWithNoAudienceDefaultsToAllAndNullChannelToInApp() {
        BroadcastSendRequest req = send(null);
        req.setChannels(java.util.Arrays.asList((String) null));
        assertThat(service(StubWebClient.always(Reply.ok(ONE))).send(req).getId()).isEqualTo("b1");
        for (String audience : new String[] {"ALL", "USERS"}) {
            assertThat(service(StubWebClient.always(Reply.ok(ONE))).send(send(audience, "PUSH")).getId()).isEqualTo("b1");
        }
    }

    @Test
    void sendRejectsBadInputWithoutCallingNms() {
        StubWebClient stub = StubWebClient.always(Reply.ok(ONE));
        NotificationProxyService service = service(stub);
        BroadcastSendRequest noChannels = send("ALL");
        noChannels.setChannels(null);

        for (BroadcastSendRequest bad : List.of(send("VENDORS", "PUSH"), send("MARTIANS", "PUSH"), send("ALL", "PIGEON"), noChannels)) {
            assertThatThrownBy(() -> service.send(bad)).isInstanceOfSatisfying(riderException.class,
                    e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        }
        assertThat(stub.seen()).isEmpty();
    }

    @Test
    void nmsRefusalIsABadGatewayAndNmsOutageIs503() {
        assertThatThrownBy(() -> service(StubWebClient.always(Reply.ok("{\"success\":false,\"message\":\"no template\"}"))).send(send("ALL", "SMS")))
                .isInstanceOfSatisfying(riderException.class, e -> {
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(e.getMessage()).isEqualTo("no template");
                });
        assertThatThrownBy(() -> service(StubWebClient.always(Reply.ok(""))).byId("x")).isInstanceOf(riderException.class);

        StubWebClient down = StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE));
        assertThatThrownBy(() -> service(down).send(send("ALL", "SMS"))).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(down.seen()).hasSize(1);
    }

    @Test
    void cancelPatchesTheCancelPath() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{}"));
        service(stub).cancel("b1");
        assertThat(stub.last()).isEqualTo("PATCH /api/v1/nms/broadcasts/b1/cancel");
    }

    @Test
    void templatesAreBase64DecodedAndFcmShownAsPush() {
        String encoded = Base64.getEncoder().encodeToString("Hello {{title}}".getBytes());
        String page = "{\"success\":true,\"responseObject\":{\"content\":["
                + "{\"id\":\"t1\",\"name\":\"N\",\"event\":\"ADMIN_BROADCAST\",\"channel\":\"FCM_PUSH\",\"subject\":\"S\",\"body\":\"" + encoded + "\"},"
                + "{\"id\":\"t2\",\"channel\":\"SMS\",\"body\":\"not base64!!\",\"active\":false},"
                + "{\"id\":\"t3\"}]}}";

        List<Map<String, Object>> templates = service(StubWebClient.always(Reply.ok(page))).listTemplates();

        assertThat(templates.get(0)).containsEntry("channel", "PUSH").containsEntry("body", "Hello {{title}}").containsEntry("active", true);
        assertThat(templates.get(1)).containsEntry("body", "not base64!!").containsEntry("active", false).containsEntry("channel", "SMS");
        assertThat(templates.get(2)).containsEntry("body", "");
    }

    @Test
    void createTemplatePostsAndEchoesTheTemplate() {
        String encoded = Base64.getEncoder().encodeToString("Body".getBytes());
        String reply = "{\"success\":true,\"responseObject\":{\"id\":\"t9\",\"channel\":\"FCM_PUSH\",\"body\":\"" + encoded + "\"}}";
        StubWebClient stub = StubWebClient.always(Reply.ok(reply));

        Map<String, Object> out = service(stub).createTemplate(Map.of("channel", "push", "body", "Body", "name", "N", "subject", "S"));

        assertThat(out).containsEntry("id", "t9").containsEntry("body", "Body").containsEntry("channel", "PUSH");
        assertThat(stub.last()).isEqualTo("POST /api/v1/nms/templates");
        assertThat(stub.bodyOf(stub.seen().get(0))).contains(Base64.getEncoder().encodeToString("Body".getBytes()))
                .contains("FCM_PUSH").contains("ADMIN_BROADCAST");
        assertThat(service(StubWebClient.always(Reply.ok(reply))).createTemplate(Map.of())).containsEntry("id", "t9");
    }
}
