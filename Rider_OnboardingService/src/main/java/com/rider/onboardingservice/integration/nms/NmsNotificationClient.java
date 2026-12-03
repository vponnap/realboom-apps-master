package com.rider.onboardingservice.integration.nms;

import org.springframework.http.HttpHeaders;
import com.rider.onboardingservice.security.TenantAccessConstants;
import com.rider.onboardingservice.common.OnboardingCommonConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.onboardingservice.integration.OutboundCallProfiles;
import com.rider.onboardingservice.security.JwtProperties;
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
 * Sends notifications through Rider_NMS ({@code POST /api/v1/nms/notify}), which renders the event's template for each
 * channel and delivers it. Best effort: a failure is logged and never affects onboarding. NMS is found at
 * {@code onboarding.notifications.nms-url} or, when that is empty, by its Eureka name.
 */
@Slf4j
@Component
public class NmsNotificationClient {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    /** A notification carries no key, so it is never repeated; the breaker stops a dead NMS from tying up threads. */
    private final ResilientCaller caller = OutboundCallProfiles.nms();
    private final JwtProperties jwtProperties;

    public NmsNotificationClient(@Value("${onboarding.notifications.nms-url:}") String nmsUrl,
                                 @Value("${onboarding.notifications.nms-discovery-url:http://REALBOOM-NMS/api/v1/nms}") String discoveryUrl,
                                 @LoadBalanced WebClient.Builder loadBalanced,
                                 ObjectMapper objectMapper,
                                 JwtProperties jwtProperties) {
        boolean explicit = nmsUrl != null && !nmsUrl.isBlank();
        this.webClient = (explicit ? WebClient.builder() : loadBalanced.clone()).filter(CorrelationIdPropagation.filter()).baseUrl(baseUrl(nmsUrl, discoveryUrl)).build();
        this.objectMapper = objectMapper;
        this.jwtProperties = jwtProperties;
    }

    /** The explicit address (with {@code /api/v1/nms} added when it names only a host), else the discovery address. */
    static String baseUrl(String explicitUrl, String discoveryUrl) {
        if (explicitUrl == null || explicitUrl.isBlank()) {
            return discoveryUrl;
        }
        String url = explicitUrl.trim().replaceAll("/+$", "");
        return url.contains(NmsConstants.NMS_API_PATH) ? url : url + NmsConstants.NMS_API_PATH;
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
            caller.callBlocking(() -> webClient.post().uri(NmsConstants.NOTIFY_PATH)
                    .header(HttpHeaders.AUTHORIZATION, OnboardingCommonConstants.BEARER_PREFIX + serviceToken())
                    .bodyValue(envelope(message))
                    .retrieve()
                    .toBodilessEntity(), Idempotency.UNSAFE);
        } catch (Exception e) {
            log.warn("onboarding.notification.failed event={} reason={}", message.event(), e.getMessage());
        }
    }

    private String serviceToken() {
        SecretKey key = Keys.hmacShaKeyFor(jwtProperties.secret().getBytes(StandardCharsets.UTF_8));
        Date now = new Date();
        return Jwts.builder()
                .subject(OnboardingCommonConstants.SERVICE_TOKEN_SUBJECT)
                .claim(OnboardingCommonConstants.ROLE_CLAIM, TenantAccessConstants.SERVICE_ROLE)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + Duration.ofMinutes(5).toMillis()))
                .signWith(key)
                .compact();
    }
}
