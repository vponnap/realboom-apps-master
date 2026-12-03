package com.rider.customerservice.client;

import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.rider.customerservice.admin.AdminCustomerConstants;
import com.rider.customerservice.admin.audit.AdminAuditEvent;
import com.rider.customerservice.admin.audit.AdminAuditPublisher;
import com.rider.customerservice.config.AuditPublishProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Best-effort delivery of domain audit events to {@code POST /api/v1/audit/internal/events} of
 * Rider_AuditService through the shared {@link ResilientCaller}. Ingest is idempotent on {@code eventId}, so
 * the call is {@link Idempotency#SAFE} and may be retried. A failure is logged and swallowed: the audit
 * trail must never undo or block the business action. The access itself is already audited by the gateway.
 */
@Component
@Slf4j
public class AuditServiceClient implements AdminAuditPublisher {

    static final String INGEST_PATH = ClientConstants.AUDIT_INGEST_PATH;

    private final WebClient webClient;
    private final ResilientCaller caller;
    private final AuditPublishProperties properties;

    public AuditServiceClient(@Qualifier("auditServiceWebClient") WebClient webClient,
                              @Qualifier("auditResilientCaller") ResilientCaller caller,
                              AuditPublishProperties properties) {
        this.webClient = webClient;
        this.caller = caller;
        this.properties = properties;
    }

    @Override
    public void publish(AdminAuditEvent event) {
        log.info("Audit {} entity={} actor={} correlationId={}", event.action(), event.entityId(),
                event.actorUserId(), event.correlationId());
        if (!properties.isEnabled()) {
            return;
        }
        try {
            Map<String, Object> body = Map.of("events", List.of(toPayload(event)));
            caller.callBlocking(() -> webClient.post()
                    .uri(INGEST_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .toBodilessEntity(), Idempotency.SAFE);
        } catch (RuntimeException e) {
            log.warn("Could not deliver audit event {} for entity {}: {}", event.action(), event.entityId(),
                    e.getMessage());
        }
    }

    private Map<String, Object> toPayload(AdminAuditEvent event) {
        Map<String, Object> details = new LinkedHashMap<>(event.details());
        details.put("action", event.action());
        details.put("entityId", event.entityId());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", UUID.randomUUID().toString());
        payload.put("eventType", AdminCustomerConstants.AUDIT_EVENT_TYPE_DOMAIN);
        payload.put("occurredAt", event.occurredAt().toString());
        payload.put("sourceService", AdminCustomerConstants.SOURCE_SERVICE);
        payload.put("userId", event.actorUserId());
        payload.put("userType", AdminCustomerConstants.AUDIT_USER_TYPE_STAFF);
        payload.put("role", event.actorRole());
        payload.put("feature", AdminCustomerConstants.SOURCE_SERVICE);
        payload.put("module", AdminCustomerConstants.AUDIT_MODULE);
        payload.put("method", event.httpMethod());
        payload.put("path", event.pathTemplate());
        payload.put("statusCode", AdminCustomerConstants.HTTP_OK);
        payload.put("outcome", AdminCustomerConstants.AUDIT_OUTCOME_SUCCESS);
        payload.put("correlationId", event.correlationId());
        if (event.tenantId() != null && !event.tenantId().isBlank()) {
            payload.put("tenantId", event.tenantId());
        }
        payload.put("appChannel", AdminCustomerConstants.AUDIT_APP_CHANNEL);
        payload.put("details", details);
        return payload;
    }
}
