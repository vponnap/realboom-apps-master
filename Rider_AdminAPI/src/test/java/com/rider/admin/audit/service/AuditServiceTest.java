package com.rider.admin.audit.service;

import com.rider.admin.audit.context.AuditHttpContext;
import com.rider.admin.audit.publisher.AuditEventPublisher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The domain audit trail: events are redacted and published, HTTP context wins, failures never break the caller. */
class AuditServiceTest {

    private AuditEventPublisher publisher;
    private AuditService service;

    @BeforeEach
    void setUp() {
        AuditHttpContext.clear();
        publisher = mock(AuditEventPublisher.class);
        service = new AuditService(publisher, Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC));
    }

    @AfterEach
    void tearDown() {
        AuditHttpContext.clear();
        MDC.clear();
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> published() {
        ArgumentCaptor<Map<String, Object>> captor = ArgumentCaptor.forClass(Map.class);
        verify(publisher).publish(captor.capture());
        return captor.getValue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void publishesADomainEventWithExplicitValuesAndRedactedSnapshots() {
        service.log("u1", "ADMIN", "driver.approve", "Driver", "d1",
                Map.of("status", "PENDING", "phone", "+91 98765 43210"), Map.of("status", "APPROVED", "password", "x"),
                true, null, "1.2.3.4", "req-1");

        Map<String, Object> e = published();
        assertThat(e).containsEntry("eventType", "DOMAIN").containsEntry("sourceService", "rider-admin-api")
                .containsEntry("userId", "u1").containsEntry("role", "ADMIN").containsEntry("outcome", "SUCCESS")
                .containsEntry("occurredAt", "2026-06-15T10:00:00Z").containsEntry("subjectType", "DRIVER")
                .containsEntry("subjectId", "d1").containsEntry("ipAddress", "1.2.3.4").containsEntry("requestId", "req-1")
                .doesNotContainKey("reasonCode").doesNotContainKey("method");
        assertThat((String) e.get("eventId")).hasSizeGreaterThanOrEqualTo(8);
        Map<String, Object> details = (Map<String, Object>) e.get("details");
        assertThat(details).containsEntry("action", "driver.approve");
        assertThat((Map<String, Object>) details.get("before")).containsEntry("status", "PENDING").containsEntry("phone", "***");
        assertThat((Map<String, Object>) details.get("after")).containsEntry("status", "APPROVED").containsEntry("password", "***");
    }

    @Test
    void httpContextTakesPrecedenceAndTheCorrelationIdIsForwarded() {
        AuditHttpContext ctx = AuditHttpContext.current();
        ctx.setRequestId("ctx-req");
        ctx.setMethod("POST");
        ctx.setEndpoint("/api/x");
        ctx.setUserAgent("JUnit");
        MDC.put("correlationId", "corr-9");

        service.log("u1", "ADMIN", "a", "R", "bad id with spaces", null, null, false, "driver_not_found", null, "explicit",
                null, null, "GET", "/other");

        Map<String, Object> e = published();
        assertThat(e).containsEntry("requestId", "ctx-req").containsEntry("method", "POST").containsEntry("path", "/api/x")
                .containsEntry("userAgent", "JUnit").containsEntry("correlationId", "corr-9")
                .containsEntry("outcome", "FAILURE").containsEntry("reasonCode", "DRIVER_NOT_FOUND")
                .doesNotContainKey("subjectId");
    }

    @Test
    void aFailingPublisherNeverBreaksTheBusinessAction() {
        when(publisher.publish(any())).thenThrow(new IllegalStateException("boom"));
        assertThatCode(() -> service.log("u", "r", "a", "R", "1", null, null, true, null, null, null)).doesNotThrowAnyException();
    }
}
