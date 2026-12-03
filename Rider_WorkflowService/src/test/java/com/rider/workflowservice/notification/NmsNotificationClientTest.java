package com.rider.workflowservice.notification;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.workflowservice.security.JwtProperties;
import com.rider.workflowservice.testsupport.StubHttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NmsNotificationClientTest {

    private static final String SECRET = "a-test-secret-of-at-least-32-characters-long";
    private final ObjectMapper mapper = new ObjectMapper();
    private StubHttpServer nms;
    private NmsNotificationClient client;

    @BeforeEach
    void setUp() {
        nms = new StubHttpServer();
        client = new NmsNotificationClient(nms.url(), "http://unused/api/v1/nms", WebClient.builder(), mapper,
                new JwtProperties(SECRET, 1), 500, 2000);
    }

    @AfterEach
    void tearDown() {
        nms.close();
    }

    @Test
    void baseUrlAddsTheNmsPathToABareHostAndFallsBackToDiscovery() {
        assertEquals("http://d/api/v1/nms", NmsNotificationClient.baseUrl(null, "http://d/api/v1/nms"));
        assertEquals("http://d/api/v1/nms", NmsNotificationClient.baseUrl("  ", "http://d/api/v1/nms"));
        assertEquals("http://h:1/api/v1/nms", NmsNotificationClient.baseUrl("http://h:1/", "x"));
        assertEquals("http://h:1/api/v1/nms", NmsNotificationClient.baseUrl("http://h:1/api/v1/nms", "x"));
    }

    @Test
    void envelopeCarriesOnlyTheFieldsThatWereGiven() {
        NmsMessage full = new NmsMessage("TASK_ASSIGNED", Map.of("k", "v"), List.of("u1"), List.of("a@b.c"), "9876543210", List.of("EMAIL"));
        JsonNode request = client.envelope(full).get("requestObject");

        assertEquals("TASK_ASSIGNED", request.get("event").asText());
        assertEquals("v", request.get("variables").get("k").asText());
        assertEquals("u1", request.get("userIds").get(0).asText());
        assertEquals("a@b.c", request.get("toEmail").get(0).asText());
        assertEquals("9876543210", request.get("toPhone").asText());
        assertEquals("EMAIL", request.get("channels").get(0).asText());
        assertFalse(client.envelope(full).get("messageID").asText().isBlank());

        JsonNode minimal = client.envelope(new NmsMessage("E", Map.of(), null, null, null, null)).get("requestObject");
        assertFalse(minimal.has("userIds"));
        assertFalse(minimal.has("toEmail"));
        assertFalse(minimal.has("toPhone"));
        assertFalse(minimal.has("channels"));

        JsonNode empties = client.envelope(new NmsMessage("E", Map.of(), List.of(), List.of(), " ", List.of())).get("requestObject");
        assertFalse(empties.has("userIds"));
        assertFalse(empties.has("toEmail"));
        assertFalse(empties.has("toPhone"));
        assertFalse(empties.has("channels"));
    }

    @Test
    void sendPostsTheEnvelopeWithAServiceBearerToken() throws Exception {
        nms.respond("/api/v1/nms/notify", 200, "{}");

        client.send(new NmsMessage("TASK_ASSIGNED", Map.of("task", "Review"), List.of("u1"), null, null, null));

        StubHttpServer.Received request = nms.requests().get(0);
        assertEquals("POST", request.method());
        assertEquals("/api/v1/nms/notify", request.path());
        assertTrue(request.headers().get("authorization").startsWith("Bearer "));
        assertEquals("TASK_ASSIGNED", mapper.readTree(request.body()).get("requestObject").get("event").asText());
    }

    @Test
    void aFailingNmsNeverBreaksTheWorkflowAndIsNotRetried() {
        nms.respond("/api/v1/nms/notify", 500, "{}");

        assertDoesNotThrow(() -> client.send(new NmsMessage("E", Map.of(), List.of("u1"), null, null, null)));

        assertEquals(1, nms.countOf("/api/v1/nms/notify"), "a notification is not idempotent, so it is attempted once");
    }

    @Test
    void anUnreachableNmsIsSwallowedToo() {
        NmsNotificationClient down = new NmsNotificationClient("http://127.0.0.1:1", "x", WebClient.builder(), mapper,
                new JwtProperties(SECRET, 1), 300, 500);

        assertDoesNotThrow(() -> down.send(new NmsMessage("E", Map.of(), List.of("u1"), null, null, null)));
    }
}
