package com.railcab.franchise.adapter.out.audit;

import java.time.Instant;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/** One DOMAIN event in the shape Rider_AuditService accepts (only the fields this service fills). Wire shape only. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuditEvent(String eventId, String eventType, Instant occurredAt, String sourceService, String userId, String feature,
                         String module, String outcome, String correlationId, String tenantId, String subjectType, String subjectId,
                         String reasonCode, Map<String, Object> details) {
}
