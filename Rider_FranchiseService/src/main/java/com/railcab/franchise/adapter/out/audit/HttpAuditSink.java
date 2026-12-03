package com.railcab.franchise.adapter.out.audit;

import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.WebClient;

import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;

/**
 * Posts batches to {@code POST /api/v1/audit/internal/events} with the service token through the shared {@link ResilientCaller}
 * (timeout, bulkhead, circuit breaker). {@link Idempotency#SAFE} because the audit service stores an event once per {@code eventId}.
 */
class HttpAuditSink implements AuditSink {

    private final WebClient client;
    private final ResilientCaller caller;
    private final String serviceToken;

    HttpAuditSink(WebClient client, ResilientCaller caller, String serviceToken) {
        this.client = client;
        this.caller = caller;
        this.serviceToken = serviceToken;
    }

    @Override
    public void send(List<AuditEvent> events) {
        caller.callBlocking(() -> client.post()
                .uri(AuditConstants.INGEST_PATH)
                .header(AuditConstants.HEADER_SERVICE_TOKEN, serviceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("events", events))
                .retrieve()
                .toBodilessEntity(), Idempotency.SAFE);
    }
}
