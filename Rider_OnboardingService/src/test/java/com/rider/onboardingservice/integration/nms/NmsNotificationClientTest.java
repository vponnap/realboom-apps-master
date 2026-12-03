package com.rider.onboardingservice.integration.nms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.security.JwtProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The NMS wire format, the address rules and the best-effort contract of notifications. */
class NmsNotificationClientTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef-secret";
    private final ObjectMapper mapper = new ObjectMapper();
    private final List<ClientRequest> sent = new ArrayList<>();

    private NmsNotificationClient client(HttpStatus answer) {
        WebClient.Builder builder = WebClient.builder().exchangeFunction(request -> {
            sent.add(request);
            return Mono.just(ClientResponse.create(answer).build());
        });
        return new NmsNotificationClient("", "http://nms.test/api/v1/nms", builder, mapper, new JwtProperties(SECRET, 1));
    }

    @Test
    void baseUrlUsesDiscoveryWhenNoAddressAndAddsTheApiPathToAHostOnlyAddress() {
        assertEquals("http://d/api", NmsNotificationClient.baseUrl(null, "http://d/api"));
        assertEquals("http://d/api", NmsNotificationClient.baseUrl("  ", "http://d/api"));
        assertEquals("http://nms:9000/api/v1/nms", NmsNotificationClient.baseUrl("http://nms:9000//", "x"));
        assertEquals("http://nms:9000/api/v1/nms", NmsNotificationClient.baseUrl("http://nms:9000/api/v1/nms/", "x"));
    }

    @Test
    void envelopeCarriesOnlyTheRecipientsThatWereGiven() {
        NmsNotificationClient c = client(HttpStatus.OK);
        JsonNode full = c.envelope(new NmsMessage("EVT", Map.of("k", "v"), List.of("u1"), List.of("a@b.co"), "+911234567890", List.of("SMS")))
                .get("requestObject");
        assertEquals("EVT", full.get("event").asText());
        assertEquals("v", full.get("variables").get("k").asText());
        assertEquals("u1", full.get("userIds").get(0).asText());
        assertEquals("a@b.co", full.get("toEmail").get(0).asText());
        assertEquals("+911234567890", full.get("toPhone").asText());
        assertEquals("SMS", full.get("channels").get(0).asText());

        JsonNode bare = c.envelope(new NmsMessage("EVT", Map.of(), List.of(), null, " ", null)).get("requestObject");
        assertFalse(bare.has("userIds") || bare.has("toEmail") || bare.has("toPhone") || bare.has("channels"));
        JsonNode emptyLists = c.envelope(new NmsMessage("EVT", Map.of(), null, List.of(), null, List.of())).get("requestObject");
        assertFalse(emptyLists.has("toEmail") || emptyLists.has("channels"));
    }

    @Test
    void sendPostsWithAServiceBearerToken() {
        client(HttpStatus.OK).send(new NmsMessage("EVT", Map.of(), List.of("u1"), null, null, null));

        ClientRequest request = sent.get(0);
        assertEquals("/api/v1/nms/notify", request.url().getPath());
        assertTrue(request.headers().getFirst("Authorization").startsWith("Bearer ey"));
    }

    @Test
    void aFailingNmsNeverBreaksTheCaller() {
        NmsNotificationClient failing = client(HttpStatus.BAD_REQUEST);
        assertDoesNotThrow(() -> failing.send(new NmsMessage("EVT", Map.of(), null, null, null, null)));
    }
}
