package com.railcab.reports.readiness.application;

import static com.railcab.reports.readiness.domain.ReadinessConstants.CONFIGURATION_EXISTS;
import static com.railcab.reports.readiness.domain.ReadinessConstants.CUSTOM_FIELDS_EXIST;
import static com.railcab.reports.readiness.domain.ReadinessConstants.PARAM_REASON;
import static com.railcab.reports.readiness.domain.ReadinessConstants.REASON_BUSY;
import static com.railcab.reports.readiness.domain.ReadinessConstants.REASON_ERROR;
import static com.railcab.reports.readiness.domain.ReadinessConstants.REASON_INTERRUPTED;
import static com.railcab.reports.readiness.domain.ReadinessConstants.REASON_TIMEOUT;
import static com.railcab.reports.readiness.domain.ReadinessConstants.SYSTEM_CONFIGURATION_EXISTS;
import static com.railcab.reports.readiness.domain.ReadinessConstants.TEMPLATE_EXISTS;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import com.railcab.reports.readiness.domain.ReadinessCheck;
import com.railcab.reports.readiness.domain.ReadinessReport;
import com.railcab.reports.readiness.domain.ReadinessStatus;
import com.railcab.reports.readiness.domain.ReportsReadinessPort;

/**
 * The use case: catalogue gate, organization scoping of every fact, per-fact failure isolation and the overall time
 * budget.
 */
class ReportsReadinessServiceTest {

    private static final String CODE = "ECOMMERCE_APP";
    private static final String ORG_A = "org-a";
    private static final String ORG_B = "org-b";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-26T10:15:30.456Z"), ZoneOffset.UTC);

    private final FakePort port = new FakePort();
    private ReportsReadinessService service;

    private ReportsReadinessService service(Duration budget, int concurrency, int queue) {
        service = new ReportsReadinessService(port, CLOCK, new ReadinessSettings(budget, concurrency, queue));
        return service;
    }

    @AfterEach
    void close() {
        port.release.countDown();
        if (service != null) {
            service.close();
        }
    }

    private static ReadinessCheck check(ReadinessReport report, String id) {
        return report.checks().stream().filter(c -> c.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void unknownApplicationIsNotApplicableForEveryCheckAndReadsNothing() {
        ReadinessReport report = service(Duration.ofSeconds(2), 4, 8).evaluate("RIDES", ORG_A);
        assertThat(report.service()).isEqualTo("reports");
        assertThat(report.checks()).hasSize(6)
                .allSatisfy(c -> assertThat(c.status()).isEqualTo(ReadinessStatus.NOT_APPLICABLE));
        assertThat(port.calls).isEmpty();
    }

    @Test
    void reportCarriesServiceApplicationOrganizationAndWholeSecondTime() {
        ReadinessReport report = service(Duration.ofSeconds(2), 4, 8).evaluate(CODE, ORG_A);
        assertThat(report.service()).isEqualTo("reports");
        assertThat(report.applicationCode()).isEqualTo(CODE);
        assertThat(report.tenantId()).isEqualTo(ORG_A);
        assertThat(report.evaluatedAt()).isEqualTo(Instant.parse("2026-10-26T10:15:30Z"));
        assertThat(report.checks()).hasSize(6);
    }

    @Test
    void organizationADataIsNeverCountedForOrganizationB() {
        port.configs.put(ORG_A, new ReportsReadinessPort.SystemConfigurationFacts(true, true, 2));
        port.fields.put(ORG_A, 3);
        port.templates.put(ORG_A, 1);
        port.reports.put(ORG_A, 4);

        ReadinessReport a = service(Duration.ofSeconds(2), 4, 8).evaluate(CODE, ORG_A);
        ReadinessReport b = service.evaluate(CODE, ORG_B);

        assertThat(a.checks()).allSatisfy(c -> assertThat(c.status()).isEqualTo(ReadinessStatus.PASS));
        assertThat(b.checks()).allSatisfy(c -> assertThat(c.status()).isEqualTo(ReadinessStatus.FAIL));
        assertThat(port.tenantsSeen).containsExactlyInAnyOrder(ORG_A, ORG_B);
    }

    @Test
    void oneFailingQueryMakesOnlyItsCheckUnknown() {
        port.templates.put(ORG_A, 2);
        port.failFields = true;
        ReadinessReport report = service(Duration.ofSeconds(2), 4, 8).evaluate(CODE, ORG_A);
        assertThat(check(report, CUSTOM_FIELDS_EXIST).status()).isEqualTo(ReadinessStatus.UNKNOWN);
        assertThat(check(report, CUSTOM_FIELDS_EXIST).params()).isEqualTo(Map.of(PARAM_REASON, REASON_ERROR));
        assertThat(check(report, TEMPLATE_EXISTS).status()).isEqualTo(ReadinessStatus.PASS);
        assertThat(check(report, SYSTEM_CONFIGURATION_EXISTS).status()).isEqualTo(ReadinessStatus.FAIL);
    }

    @Test
    void aFactNotReadWithinTheBudgetIsUnknownWithReasonTimeout() {
        port.blockReports = true;
        ReadinessReport report = service(Duration.ofMillis(150), 4, 8).evaluate(CODE, ORG_A);
        assertThat(check(report, CONFIGURATION_EXISTS).params()).containsEntry(PARAM_REASON, REASON_TIMEOUT);
        assertThat(check(report, SYSTEM_CONFIGURATION_EXISTS).status()).isEqualTo(ReadinessStatus.FAIL);
    }

    @Test
    void aFullPoolGivesUnknownBusy() {
        port.blockConfig = true;
        ReadinessReport report = service(Duration.ofMillis(150), 1, 1).evaluate(CODE, ORG_A);
        assertThat(check(report, SYSTEM_CONFIGURATION_EXISTS).params()).containsEntry(PARAM_REASON, REASON_TIMEOUT);
        assertThat(check(report, TEMPLATE_EXISTS).params()).containsEntry(PARAM_REASON, REASON_BUSY);
        assertThat(check(report, CONFIGURATION_EXISTS).params()).containsEntry(PARAM_REASON, REASON_BUSY);
    }

    @Test
    void anInterruptedCallerGetsUnknownAndKeepsItsInterruptFlag() {
        port.blockConfig = true;
        service(Duration.ofSeconds(5), 4, 8);
        Thread.currentThread().interrupt();
        try {
            ReadinessReport report = service.evaluate(CODE, ORG_A);
            assertThat(check(report, SYSTEM_CONFIGURATION_EXISTS).params())
                    .containsEntry(PARAM_REASON, REASON_INTERRUPTED);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    /** In-memory facts keyed by organization; records what was asked. */
    private static final class FakePort implements ReportsReadinessPort {
        final Map<String, SystemConfigurationFacts> configs = new ConcurrentHashMap<>();
        final Map<String, Integer> fields = new ConcurrentHashMap<>();
        final Map<String, Integer> templates = new ConcurrentHashMap<>();
        final Map<String, Integer> reports = new ConcurrentHashMap<>();
        final Set<String> tenantsSeen = ConcurrentHashMap.newKeySet();
        final List<String> calls = new CopyOnWriteArrayList<>();
        final CountDownLatch release = new CountDownLatch(1);
        volatile boolean failFields;
        volatile boolean blockReports;
        volatile boolean blockConfig;

        @Override
        public Optional<SystemConfigurationFacts> systemConfiguration(String tenantId, String productName) {
            seen("config", tenantId);
            if (blockConfig) {
                await();
            }
            return Optional.ofNullable(configs.get(tenantId));
        }

        @Override
        public int customFieldCount(String tenantId, String productName) {
            seen("fields", tenantId);
            if (failFields) {
                throw new IllegalStateException("store down");
            }
            return fields.getOrDefault(tenantId, 0);
        }

        @Override
        public int activeTemplateCount(String tenantId, String productName) {
            seen("templates", tenantId);
            return templates.getOrDefault(tenantId, 0);
        }

        @Override
        public int reportConfigurationCount(String tenantId, String productName) {
            seen("reports", tenantId);
            if (blockReports) {
                await();
            }
            return reports.getOrDefault(tenantId, 0);
        }

        private void seen(String call, String tenantId) {
            calls.add(call);
            tenantsSeen.add(tenantId);
        }

        private void await() {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
