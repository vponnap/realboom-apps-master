package com.railcab.config.qa.adapter.out.audit;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import com.railcab.config.qa.config.QaAuditProperties;
import com.railcab.config.qa.domain.QaStudioAudit;
import com.railcab.config.qa.domain.QaStudioCase;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;

import reactor.core.publisher.Mono;

/**
 * Domain audit events of the Test Case Studio. Every change is always written to the log as one structured line
 * ({@code config.qa.studio.audit ...}); when {@code railcab.config.qa.audit.enabled=true} it is also sent to the audit
 * service as a DOMAIN event ({@code POST /api/v1/audit/internal/events}, service token) with the case as it was and as it
 * is, described by {@link QaStudioAuditSummary} (never the body or the assertions, which can be long). Best effort: a
 * failure to send is logged and never fails the change.
 */
@Component
public class QaStudioAuditPublisher implements QaStudioAudit {
    private static final Logger log = LoggerFactory.getLogger(QaStudioAuditPublisher.class);
    private static final String EVENTS_PATH = "/api/v1/audit/internal/events";
    private static final String TOKEN_HEADER = "X-Rider-Service-Token";
    private static final String SOURCE = "rider-config";
    private static final String SUBJECT_TYPE = "QA_STUDIO_CASE";

    private final QaAuditProperties properties;
    private final String serviceToken;
    private final ResilientCaller caller;
    private final Clock clock;
    private final WebClient client;

    public QaStudioAuditPublisher(QaAuditProperties properties, @Value("${rider.internal.service-token:}") String serviceToken,
                                  @Qualifier("qaAuditResilientCaller") ResilientCaller caller, Clock clock) {
        this.properties = properties;
        this.serviceToken = serviceToken;
        this.caller = caller;
        this.clock = clock;
        boolean send = properties.enabled() && serviceToken != null && !serviceToken.isBlank();
        if (properties.enabled() && !send) {
            log.warn("config.qa.studio.audit.not-sent reason=no-service-token");
        }
        this.client = send ? WebClient.builder().baseUrl(properties.baseUrl().trim().replaceAll("/+$", ""))
                .filter(CorrelationIdPropagation.filter()).build() : null;
    }

    @Override
    public void record(Action action, String userId, QaStudioCase before, QaStudioCase after) {
        QaStudioCase subject = after != null ? after : before;
        String changed = QaStudioAuditSummary.changed(before, after);
        log.info("config.qa.studio.audit action={} case={} id={} user={} changed=[{}] before=[{}] after=[{}]", action,
                subject.tcId(), subject.id(), userId, changed, QaStudioAuditSummary.of(before), QaStudioAuditSummary.of(after));
        if (client != null) {
            send(action, userId, subject, changed, before, after);
        }
    }

    private void send(Action action, String userId, QaStudioCase subject, String changed, QaStudioCase before, QaStudioCase after) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("action", action.name());
        details.put("tcId", subject.tcId());
        details.put("name", subject.name());
        details.put("changed", changed);
        details.put("before", QaStudioAuditSummary.of(before));
        details.put("after", QaStudioAuditSummary.of(after));
        Map<String, Object> event = new LinkedHashMap<>();
        event.put("eventId", "qa-studio-" + UUID.randomUUID());
        event.put("eventType", "DOMAIN");
        event.put("occurredAt", clock.instant().toString());
        event.put("sourceService", SOURCE);
        event.put("userId", userId);
        event.put("feature", SOURCE);
        event.put("module", "CONFIGURATION");
        event.put("subjectType", SUBJECT_TYPE);
        event.put("subjectId", subject.id());
        event.put("reasonCode", action.name());
        event.put("details", details);
        try {
            caller.callBlocking(() -> client.post().uri(EVENTS_PATH).header(TOKEN_HEADER, serviceToken)
                    .contentType(MediaType.APPLICATION_JSON).bodyValue(Map.of("events", List.of(event)))
                    .exchangeToMono(response -> response.releaseBody().then(Mono.defer(() -> response.statusCode().isError()
                            ? Mono.<Integer>error(WebClientResponseException.create(response.statusCode().value(),
                                    "Audit service answered HTTP " + response.statusCode().value(), response.headers().asHttpHeaders(),
                                    new byte[0], java.nio.charset.StandardCharsets.UTF_8))
                            : Mono.just(response.statusCode().value())))),
                    Idempotency.SAFE);
        } catch (RuntimeException e) {
            log.warn("config.qa.studio.audit.not-sent reason={} case={}", e.getClass().getSimpleName(), subject.tcId());
        }
    }
}
