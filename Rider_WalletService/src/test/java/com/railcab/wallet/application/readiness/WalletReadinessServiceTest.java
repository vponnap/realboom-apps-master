package com.railcab.wallet.application.readiness;

import com.railcab.wallet.application.port.WalletReadinessPort;
import com.railcab.wallet.domain.model.WalletApp;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;

import static com.railcab.wallet.application.readiness.ReadinessConstants.*;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * The use case: catalogue gate, organization scoping of every organization-owned fact, per-fact failure isolation and
 * the overall time budget.
 */
class WalletReadinessServiceTest {

    private static final String CODE = "BESTRIDE_RIDER_APP";
    private static final String ORG_A = "org-a";
    private static final String ORG_B = "org-b";
    private static final Instant NOW = Instant.parse("2026-10-26T10:15:30.789Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final FakePort port = new FakePort();
    private WalletReadinessService service;

    private WalletReadinessService service(Duration budget, int concurrency, int queue) {
        service = new WalletReadinessService(port, CLOCK, new ReadinessSettings(budget, concurrency, queue));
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
        ReadinessReport report = service(Duration.ofSeconds(2), 4, 8).evaluate("SOMETHING_ELSE", ORG_A);
        assertThat(report.service()).isEqualTo("wallet");
        assertThat(report.applicationCode()).isEqualTo("SOMETHING_ELSE");
        assertThat(report.tenantId()).isEqualTo(ORG_A);
        assertThat(report.checks()).hasSize(6)
                .allSatisfy(c -> assertThat(c.status()).isEqualTo(ReadinessStatus.NOT_APPLICABLE));
        assertThat(port.calls).isEmpty();
    }

    @Test
    void reportCarriesServiceApplicationOrganizationAndWholeSecondTime() {
        port.apps.put(CODE, new WalletApp(CODE, "BestRide", true, true, true, 0));
        ReadinessReport report = service(Duration.ofSeconds(2), 4, 8).evaluate(CODE, ORG_A);
        assertThat(report.service()).isEqualTo(SERVICE);
        assertThat(report.applicationCode()).isEqualTo(CODE);
        assertThat(report.tenantId()).isEqualTo(ORG_A);
        assertThat(report.evaluatedAt()).isEqualTo(Instant.parse("2026-10-26T10:15:30Z"));
        assertThat(report.checks()).hasSize(6);
    }

    @Test
    void organizationADataIsNeverCountedForOrganizationB() {
        port.apps.put(CODE, new WalletApp(CODE, "BestRide", true, true, true, 0));
        port.treasuries.add(ORG_A);
        port.accounts.put(ORG_A, new WalletReadinessPort.SystemAccounts(WalletReadinessRules.EXPECTED_SYSTEM_ACCOUNTS, 0));
        port.accounts.put(ORG_B, new WalletReadinessPort.SystemAccounts(WalletReadinessRules.EXPECTED_SYSTEM_ACCOUNTS, 1));

        ReadinessReport a = service(Duration.ofSeconds(2), 4, 8).evaluate(CODE, ORG_A);
        ReadinessReport b = service.evaluate(CODE, ORG_B);

        assertThat(check(a, TREASURY_CONFIGURED).status()).isEqualTo(ReadinessStatus.PASS);
        assertThat(check(a, SYSTEM_ACCOUNTS_READY).status()).isEqualTo(ReadinessStatus.PASS);
        assertThat(check(b, TREASURY_CONFIGURED).status()).isEqualTo(ReadinessStatus.FAIL);
        assertThat(check(b, SYSTEM_ACCOUNTS_READY).status()).isEqualTo(ReadinessStatus.FAIL);
        // every organization-owned read was asked for exactly the organization in question
        assertThat(port.tenantsSeen).containsExactlyInAnyOrder(ORG_A, ORG_B);
    }

    @Test
    void oneFailingQueryMakesOnlyItsChecksUnknown() {
        port.apps.put(CODE, new WalletApp(CODE, "BestRide", true, true, true, 0));
        port.failTreasury = true;
        ReadinessReport report = service(Duration.ofSeconds(2), 4, 8).evaluate(CODE, ORG_A);
        assertThat(check(report, TREASURY_CONFIGURED).status()).isEqualTo(ReadinessStatus.UNKNOWN);
        assertThat(check(report, TREASURY_CONFIGURED).params()).containsEntry(PARAM_REASON, REASON_ERROR);
        assertThat(check(report, APP_REGISTERED).status()).isEqualTo(ReadinessStatus.PASS);
        assertThat(check(report, SYSTEM_ACCOUNTS_READY).status()).isEqualTo(ReadinessStatus.PASS);
    }

    @Test
    void aFactNotReadWithinTheBudgetIsUnknownWithReasonTimeout() {
        port.apps.put(CODE, new WalletApp(CODE, "BestRide", true, true, true, 0));
        port.blockTreasury = true;
        ReadinessReport report = service(Duration.ofMillis(150), 4, 8).evaluate(CODE, ORG_A);
        assertThat(check(report, TREASURY_CONFIGURED).status()).isEqualTo(ReadinessStatus.UNKNOWN);
        assertThat(check(report, TREASURY_CONFIGURED).params()).containsEntry(PARAM_REASON, REASON_TIMEOUT);
        assertThat(check(report, APP_REGISTERED).status()).isEqualTo(ReadinessStatus.PASS);
    }

    @Test
    void aFullPoolGivesUnknownBusyInsteadOfQueueingWithoutBound() {
        port.apps.put(CODE, new WalletApp(CODE, "BestRide", true, true, true, 0));
        port.blockApp = true;
        // one worker (busy with the blocked app query) and one queue slot: the treasury query waits in the queue, the last fact is refused
        ReadinessReport report = service(Duration.ofMillis(150), 1, 1).evaluate(CODE, ORG_A);
        assertThat(check(report, APP_REGISTERED).params()).containsEntry(PARAM_REASON, REASON_TIMEOUT);
        assertThat(check(report, TREASURY_CONFIGURED).params()).containsEntry(PARAM_REASON, REASON_TIMEOUT);
        assertThat(check(report, SYSTEM_ACCOUNTS_READY).params()).containsEntry(PARAM_REASON, REASON_BUSY);
    }

    @Test
    void anInterruptedCallerGetsUnknownAndKeepsItsInterruptFlag() {
        port.apps.put(CODE, new WalletApp(CODE, "BestRide", true, true, true, 0));
        port.blockApp = true;
        service(Duration.ofSeconds(5), 4, 8);
        Thread.currentThread().interrupt();
        try {
            ReadinessReport report = service.evaluate(CODE, ORG_A);
            assertThat(check(report, APP_REGISTERED).params()).containsEntry(PARAM_REASON, REASON_INTERRUPTED);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }

    /** In-memory facts keyed by organization; records what was asked. */
    private static final class FakePort implements WalletReadinessPort {
        final Map<String, WalletApp> apps = new HashMap<>();
        final Set<String> treasuries = new HashSet<>();
        final Map<String, SystemAccounts> accounts = new HashMap<>();
        final Set<String> tenantsSeen = ConcurrentHashMap.newKeySet();
        final List<String> calls = new java.util.concurrent.CopyOnWriteArrayList<>();
        final CountDownLatch release = new CountDownLatch(1);
        volatile boolean failTreasury;
        volatile boolean blockTreasury;
        volatile boolean blockApp;

        @Override
        public Optional<WalletApp> findApp(String appCode) {
            calls.add("app");
            if (blockApp) {
                await();
            }
            return Optional.ofNullable(apps.get(appCode));
        }

        @Override
        public boolean treasuryConfigured(String tenantId, String appCode) {
            calls.add("treasury");
            tenantsSeen.add(tenantId);
            if (blockTreasury) {
                await();
            }
            if (failTreasury) {
                throw new IllegalStateException("db down");
            }
            return treasuries.contains(tenantId);
        }

        @Override
        public SystemAccounts systemAccounts(String tenantId, String appCode) {
            calls.add("accounts");
            tenantsSeen.add(tenantId);
            return accounts.getOrDefault(tenantId, new SystemAccounts(0, 0));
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
