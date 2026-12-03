package com.rider.admin.audit.service;

import static com.rider.admin.audit.publisher.AuditPublishConstants.*;

import com.rider.admin.audit.context.AuditHttpContext;
import com.rider.admin.audit.publisher.AuditEventPublisher;
import com.rider.admin.audit.publisher.AuditPayloadRedactor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Domain audit trail of the admin facade. Events are no longer stored locally: they are redacted and handed to
 * {@link AuditEventPublisher}, which delivers them to Rider_AuditService in the background. Logging never throws
 * and never blocks, so it cannot fail or slow an admin action. (The older local {@code audit_logs} data is kept
 * but nothing writes to it any more.)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private static final String CORRELATION_MDC_KEY = "correlationId";
    private static final String TENANT_MDC_KEY = "tenantId";

    private final AuditEventPublisher publisher;
    private final Clock clock;

    public void log(String adminUserId, String role, String action, String resourceType,
                    String resourceId, Map<String, Object> before, Map<String, Object> after,
                    boolean success, String errorCode, String ipAddress, String requestId) {
        log(adminUserId, role, action, resourceType, resourceId, before, after,
                success, errorCode, ipAddress, requestId, null, null, null, null);
    }

    /** The request/response payload and httpMethod/endpoint arguments are only fallbacks for calls outside an HTTP request. */
    public void log(String adminUserId, String role, String action, String resourceType,
                    String resourceId, Map<String, Object> before, Map<String, Object> after,
                    boolean success, String errorCode, String ipAddress, String requestId,
                    Map<String, Object> requestPayload, Map<String, Object> responsePayload,
                    String httpMethod, String endpoint) {
        try {
            AuditHttpContext ctx = AuditHttpContext.current();
            String rid = ctx.getRequestId() != null ? ctx.getRequestId() : requestId;

            Map<String, Object> details = new LinkedHashMap<>();
            details.put("action", action);
            details.put("resourceType", resourceType);
            if (resourceId != null) details.put("resourceId", resourceId);
            if (errorCode != null) details.put("errorCode", errorCode);
            if (before != null) details.put("before", AuditPayloadRedactor.redact(before));
            if (after != null) details.put("after", AuditPayloadRedactor.redact(after));

            Map<String, Object> event = new LinkedHashMap<>();
            event.put("eventId", UUID.randomUUID().toString());
            event.put("eventType", EVENT_TYPE_DOMAIN);
            event.put("occurredAt", clock.instant().toString());
            event.put("sourceService", SOURCE_SERVICE);
            put(event, "userId", adminUserId);
            put(event, "role", role);
            event.put("feature", FEATURE);
            put(event, "module", AuditPayloadRedactor.upperSnake(resourceType, MAX_SUBJECT_TYPE));
            put(event, "method", ctx.getMethod() != null ? ctx.getMethod() : httpMethod);
            put(event, "path", ctx.getEndpoint() != null ? ctx.getEndpoint() : endpoint);
            event.put("outcome", success ? OUTCOME_SUCCESS : OUTCOME_FAILURE);
            put(event, "correlationId", MDC.get(CORRELATION_MDC_KEY) != null ? MDC.get(CORRELATION_MDC_KEY) : rid);
            put(event, "requestId", rid);
            put(event, "ipAddress", ipAddress);
            put(event, "userAgent", ctx.getUserAgent());
            event.put("appChannel", APP_CHANNEL);
            put(event, "tenantId", MDC.get(TENANT_MDC_KEY));
            put(event, "subjectType", AuditPayloadRedactor.upperSnake(resourceType, MAX_SUBJECT_TYPE));
            put(event, "subjectId", resourceId != null && SUBJECT_ID_OK.matcher(resourceId).matches() ? resourceId : null);
            put(event, "reasonCode", AuditPayloadRedactor.upperSnake(errorCode, MAX_REASON));
            event.put("details", details);

            publisher.publish(event);
        } catch (RuntimeException e) {
            log.error("Failed to publish audit event for action {}: {}", action, e.getClass().getName());
        }
    }

    private static void put(Map<String, Object> event, String key, String value) {
        if (value != null && !value.isBlank()) event.put(key, value);
    }
}
