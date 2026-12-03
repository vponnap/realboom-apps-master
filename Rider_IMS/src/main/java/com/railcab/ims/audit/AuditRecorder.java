package com.railcab.ims.audit;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.stereotype.Component;

/** Thin recording facade used by every other module — stamps id/time/correlation id and appends. */
@Component
public class AuditRecorder {

    private final AuditEventRepository repository;

    public AuditRecorder(AuditEventRepository repository) {
        this.repository = repository;
    }

    public void record(String subjectType, String subjectId, String action, String actorId,
            String beforeValue, String afterValue, String reason) {
        repository.append(AuditEvent.builder()
                .id(UUID.randomUUID().toString())
                .occurredAt(Instant.now())
                .actorId(actorId)
                .subjectType(subjectType)
                .subjectId(subjectId)
                .action(action)
                .beforeValue(beforeValue)
                .afterValue(afterValue)
                .reason(reason)
                .correlationId(MDC.get("correlationId"))
                .build());
    }
}
