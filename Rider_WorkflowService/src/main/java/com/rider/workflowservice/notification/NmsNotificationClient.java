package com.rider.workflowservice.notification;

import org.springframework.http.HttpHeaders;
import com.rider.workflowservice.common.CommonConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.rider.workflowservice.config.OutboundHttp;
import com.rider.workflowservice.security.JwtProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.UUID;

/**
 * Sends notifications through Rider_NMS ({@code POST /api/v1/nms/notify}), which renders the event's template for
 * each channel and delivers it (email, SMS, WhatsApp, push, in-app). Best effort: a failure is logged and never
 * affects the workflow. NMS is found at {@code workflow.notifications.nms-url} or, when that is empty, by its
 * Eureka name.
 */
@Slf4j
@Component
public class NmsNotificationClient {

    static final String NMS_API_PATH = "/api/v1/nms";
    private static final Duration TIMEOUT = Duration.ofSeconds(8);

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final ObjectMapper objectMapper;
    private final JwtProperties jwtProperties;

    public NmsNotificationClient(@Value("${workflow.notifications.nms-url:}") String nmsUrl,
                                 @Value("${workflow.notifications.nms-discovery-url:http://REALBOOM-NMS/api/v1/nms}") String discoveryUrl,
                                 @LoadBalanced WebClient.Builder loadBalanced,
                                 ObjectMapper objectMapper,
                                 JwtProperties jwtProperties,
                                 @Value("${workflow.http.connect-timeout-ms:3000}") long connectMs,
                                 @Value("${workflow.http.response-timeout-ms:10000}") long responseMs) {
        boolean explicit = nmsUrl != null && !nmsUrl.isBlank();
        this.webClient = (explicit ? WebClient.builder() : loadBalanced.clone())
                .clientConnector(OutboundHttp.connector(Duration.ofMillis(connectMs), Duration.ofMillis(responseMs)))
                .filter(CorrelationIdPropagation.filter())
                .baseUrl(baseUrl(nmsUrl, discoveryUrl)).build();
        // A notification is not keyed, so it is never repeated (UNSAFE); the breaker stops a dead NMS from tying up threads.
        this.caller = new ResilientCaller("nms", ResilienceProfile.defaults().withCallTimeout(TIMEOUT).withMaxAttempts(1));
        this.objectMapper = objectMapper;
        this.jwtProperties = jwtProperties;
    }

    /** The explicit address (with {@code /api/v1/nms} added when it names only a host), else the discovery address. */
    static String baseUrl(String explicitUrl, String discoveryUrl) {
        if (explicitUrl == null || explicitUrl.isBlank()) {
            return discoveryUrl;
        }
        String url = explicitUrl.trim().replaceAll("/+$", "");
        return url.contains(NMS_API_PATH) ? url : url + NMS_API_PATH;
    }

    /** The NMS wire format: {@code {messageID, requestObject: {event, variables, userIds, toEmail, toPhone, channels}}}. */
    ObjectNode envelope(NmsMessage message) {
        ObjectNode request = objectMapper.createObjectNode();
        request.put("event", message.event());
        request.set("variables", objectMapper.valueToTree(message.variables()));
        if (message.userIds() != null && !message.userIds().isEmpty()) {
            request.set("userIds", objectMapper.valueToTree(message.userIds()));
        }
        if (message.toEmail() != null && !message.toEmail().isEmpty()) {
            request.set("toEmail", objectMapper.valueToTree(message.toEmail()));
        }
        if (message.toPhone() != null && !message.toPhone().isBlank()) {
            request.put("toPhone", message.toPhone());
        }
        if (message.channels() != null && !message.channels().isEmpty()) {
            request.set("channels", objectMapper.valueToTree(message.channels()));
        }
        ObjectNode envelope = objectMapper.createObjectNode();
        envelope.put("messageID", UUID.randomUUID().toString());
        envelope.set("requestObject", request);
        return envelope;
    }

    public void send(NmsMessage message) {
        try {
            caller.callBlocking(() -> webClient.post().uri("/notify")
                    .header(HttpHeaders.AUTHORIZATION, CommonConstants.BEARER_PREFIX + serviceToken())
                    .bodyValue(envelope(message))
                    .retrieve()
                    .toBodilessEntity(), Idempotency.UNSAFE);
        } catch (Exception e) {
            log.warn("workflow.notification.failed event={} users={} reason={}", message.event(), message.userIds(), e.getMessage());
        }
    }

    private String serviceToken() {
        SecretKey key = Keys.hmacShaKeyFor(jwtProperties.secret().getBytes(StandardCharsets.UTF_8));
        Date now = new Date();
        return Jwts.builder()
                .subject(CommonConstants.SERVICE_SUBJECT)
                .claim(CommonConstants.ROLE_CLAIM, CommonConstants.SERVICE_ROLE)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + OutboundHttp.SERVICE_TOKEN_TTL.toMillis()))
                .signWith(key)
                .compact();
    }
}
