package com.matrimonial.api.service.notification;

import com.matrimonial.api.util.ServiceCallConstants;
import com.matrimonial.api.config.InternalServiceProperties;
import com.matrimonial.api.config.NmsProperties;
import com.matrimonial.api.service.workflow.ServiceTokens;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Sends one notification through Rider_NMS ({@code POST /api/v1/nms/notify}). NMS renders the event's template per
 * channel and delivers, keeps the attempt log and reports to the audit trail. Best effort: a failure is logged and never
 * reaches the caller. A notification carries no idempotency key, so it is never retried.
 */
@Component
public class NmsClient {

    private static final Logger log = LoggerFactory.getLogger(NmsClient.class);

    /** What to deliver and to whom: NMS channels to attempt (IN_APP, FCM_PUSH, EMAIL, SMS) for the given user ids. */
    public record Message(String event, Map<String, String> variables, List<String> userIds, List<String> channels,
                          String recipientUserId, String toEmail, String toPhone) {

        /** A message to the user's id only (in-app and push); email and SMS need an address, see the full constructor. */
        public Message(String event, Map<String, String> variables, List<String> userIds, List<String> channels,
                       String recipientUserId) {
            this(event, variables, userIds, channels, recipientUserId, null, null);
        }
    }

    private final WebClient webClient;
    private final ResilientCaller caller;

    public NmsClient(NmsProperties properties, InternalServiceProperties internal) {
        Duration timeout = Duration.ofMillis(Math.max(properties.getTimeoutMs(), ServiceCallConstants.MIN_CALL_TIMEOUT_MS));
        this.webClient = WebClient.builder()
                .baseUrl(properties.getBaseUrl())
                .clientConnector(new ReactorClientHttpConnector(HttpClient.create().responseTimeout(timeout)))
                .filter(CorrelationIdPropagation.filter())
                .filter(ServiceTokens.filter(internal.getWorkflowJwtSecret(), ServiceCallConstants.SERVICE_NAME))
                .build();
        this.caller = new ResilientCaller(NotificationConstants.NMS_CALLER,
                ResilienceProfile.defaults().withCallTimeout(timeout).withMaxAttempts(NotificationConstants.NMS_MAX_ATTEMPTS));
    }

    /** Builds the NMS wire format: {@code {messageID, requestObject: {...}}} with the origin filled in. */
    static Map<String, Object> envelope(Message message) {
        Map<String, Object> request = new java.util.LinkedHashMap<>();
        request.put("event", message.event());
        request.put("variables", message.variables());
        request.put("sourceService", ServiceCallConstants.SERVICE_NAME);
        request.put("eventCode", message.event());
        if (message.recipientUserId() != null) {
            request.put("entityType", NotificationConstants.ENTITY_TYPE_USER);
            request.put("entityId", message.recipientUserId());
        }
        if (message.toEmail() != null && !message.toEmail().isBlank()) {
            request.put("toEmail", List.of(message.toEmail()));
        }
        if (message.toPhone() != null && !message.toPhone().isBlank()) {
            request.put("toPhone", message.toPhone());
        }
        putIfPresent(request, "userIds", message.userIds());
        putIfPresent(request, "channels", message.channels());
        return Map.of("messageID", UUID.randomUUID().toString(), "requestObject", request);
    }

    private static void putIfPresent(Map<String, Object> request, String key, List<String> values) {
        if (values != null && !values.isEmpty()) {
            request.put(key, values);
        }
    }

    public void send(Message message) {
        try {
            caller.callBlocking(() -> webClient.post().uri(NotificationConstants.NOTIFY_PATH)
                    .bodyValue(envelope(message))
                    .retrieve()
                    .toBodilessEntity(), Idempotency.UNSAFE);
        } catch (RuntimeException e) {
            log.warn("nms.notification.failed event={} user={} reason={}", message.event(), message.recipientUserId(),
                    e.getClass().getSimpleName());
        }
    }
}
