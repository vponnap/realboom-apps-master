package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

import com.railcab.franchise.application.SaleReconciliationService;
import com.railcab.franchise.application.SaleReconciliationUseCase.RunDetail;
import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionConstants;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.reconciliation.MismatchType;
import com.railcab.franchise.domain.reconciliation.ReconciliationConstants;
import com.railcab.franchise.domain.reconciliation.ReconciliationRun;
import com.railcab.franchise.domain.reconciliation.ReconciliationRunStatus;
import com.railcab.franchise.domain.reconciliation.ReconciliationSettings;
import com.railcab.franchise.domain.reconciliation.WalletSaleJournals;
import com.railcab.franchise.support.PostgresTestDatabase;
import com.railcab.franchise.support.RecordingAudit;
import com.railcab.resilient.DownstreamUnavailableException;

/**
 * The nightly reconciliation (V29) on a real PostgreSQL with Wallet faked: a matching day, every kind of mismatch stored and
 * audited, an idempotent rerun, organizations kept apart, and Wallet down marking the day FAILED and retrying it the next night.
 */
class SaleReconciliationOnPostgresTest {

    private static final String A = "org-a";
    private static final String B = "org-b";
    private static final String RIDE = "RIDE_COMPLETED";
    private static final LocalDate DAY = LocalDate.parse("2026-11-09");
    private static final Instant DURING_DAY = Instant.parse("2026-11-09T10:00:00Z");
    private static final Instant NIGHT = Instant.parse("2026-11-10T03:00:00Z");

    private PostgresTestDatabase db;
    private JdbcLedgerStore ledger;
    private JdbcSaleReconciliationStore store;
    private FakeWallet wallet;
    private RecordingAudit audit;
    private MovableClock clock;
    private SaleReconciliationService service;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        ledger = new JdbcLedgerStore(db.jdbc());
        store = new JdbcSaleReconciliationStore(db.jdbc(), new DataSourceTransactionManager(db.dataSource()));
        wallet = new FakeWallet();
        audit = new RecordingAudit();
        clock = new MovableClock(NIGHT);
        service = new SaleReconciliationService(new JdbcSplitLog(db.jdbc()), wallet, store, audit,
                new ReconciliationSettings(1, 7, 1000, 100, 50, 2, Duration.ofMinutes(30), Duration.ofHours(12)), clock);
    }

    /** A ride split 10 to the platform and the rest to the driver, in Franchise's ledger. */
    private void split(String tenant, String event, String gross, Instant at) {
        BigDecimal total = new BigDecimal(gross);
        ledger.append(new LedgerEntry(event + "-p", tenant, null, event, RIDE, CommissionParty.PLATFORM, "PLATFORM", new BigDecimal("10.00"),
                "INR", "plan-1", 1, at, null));
        ledger.append(new LedgerEntry(event + "-d", tenant, null, event, RIDE, CommissionParty.PROVIDER, "driver-1",
                total.subtract(new BigDecimal("10.00")), "INR", "plan-1", 1, at, null));
    }

    private void reverse(String tenant, String event, Instant at) {
        ledger.append(new LedgerEntry(event + "-p-r", tenant, null, CommissionConstants.REVERSAL_EVENT_PREFIX + event, RIDE,
                CommissionParty.PLATFORM, "PLATFORM", new BigDecimal("-10.00"), "INR", "plan-1", 1, at, event + "-p"));
    }

    private void book(String tenant, String event, String gross, String platform, String status, Instant at) {
        BigDecimal total = new BigDecimal(gross);
        wallet.book(tenant, at, new WalletSaleJournals.Sale(event, RIDE, status, total,
                List.of(new WalletSaleJournals.Share("PLATFORM", null, new BigDecimal(platform)),
                        new WalletSaleJournals.Share("PROVIDER", "driver-1", total.subtract(new BigDecimal(platform))))));
    }

    private ReconciliationRun onlyRun(String tenant) {
        Paging.Result<ReconciliationRun> runs = service.runs(tenant, new Paging.Query(0, 20));
        assertThat(runs.items()).hasSize(1);
        return runs.items().get(0);
    }

    private int count(String table) {
        return db.jdbc().queryForObject("select count(*) from " + table, Map.of(), Integer.class);
    }

    @Test
    void aDayWhereFranchiseAndWalletAgreeIsMatched() {
        for (int i = 1; i <= 3; i++) {
            split(A, "ride-" + i, "100.00", DURING_DAY);
            book(A, "ride-" + i, "100.00", "10.00", "POSTED", DURING_DAY);
        }

        SaleReconciliationService.NightSummary night = service.runNightly();

        assertThat(night.checked()).isEqualTo(1);
        ReconciliationRun run = onlyRun(A);
        assertThat(run.businessDay()).isEqualTo(DAY);
        assertThat(run.status()).isEqualTo(ReconciliationRunStatus.MATCHED);
        assertThat(run.franchiseEvents()).isEqualTo(3);
        assertThat(run.walletEvents()).as("read over two Wallet pages of 2").isEqualTo(3);
        assertThat(run.matched()).isEqualTo(3);
        RunDetail detail = service.run(A, run.id(), new Paging.Query(0, 50));
        assertThat(detail.verticals()).singleElement().satisfies(v -> {
            assertThat(v.franchiseGross()).isEqualByComparingTo("300.00");
            assertThat(v.walletGross()).isEqualByComparingTo("300.00");
        });
        assertThat(detail.mismatches().items()).isEmpty();
        assertThat(audit.changes).isEmpty();
    }

    @Test
    void everyKindOfMismatchIsStoredAndAudited() {
        split(A, "missing-in-wallet", "100.00", DURING_DAY);
        book(A, "missing-in-franchise", "70.00", "10.00", "POSTED", DURING_DAY);
        split(A, "amount", "100.00", DURING_DAY);
        book(A, "amount", "120.00", "10.00", "POSTED", DURING_DAY);
        split(A, "split", "100.00", DURING_DAY);
        book(A, "split", "100.00", "20.00", "POSTED", DURING_DAY);
        split(A, "reversed-both", "100.00", DURING_DAY);
        reverse(A, "reversed-both", DURING_DAY.plusSeconds(60));
        book(A, "reversed-both", "100.00", "10.00", "REVERSED", DURING_DAY);
        split(A, "split-yesterday", "50.00", DURING_DAY.minus(Duration.ofDays(1)));
        book(A, "split-yesterday", "50.00", "10.00", "POSTED", DURING_DAY);

        service.runNightly();

        ReconciliationRun run = onlyRun(A);
        assertThat(run.status()).isEqualTo(ReconciliationRunStatus.MISMATCHED);
        assertThat(run.mismatches()).isEqualTo(4);
        assertThat(run.matched()).as("the sale reversed on both sides").isEqualTo(1);
        RunDetail detail = service.run(A, run.id(), new Paging.Query(0, 50));
        assertThat(detail.mismatches().items()).extracting(m -> m.eventId() + "=" + m.type()).containsExactlyInAnyOrder(
                "missing-in-wallet=" + MismatchType.MISSING_IN_WALLET, "missing-in-franchise=" + MismatchType.MISSING_IN_FRANCHISE,
                "amount=" + MismatchType.AMOUNT_DIFFERS, "split=" + MismatchType.SPLIT_DIFFERS);
        assertThat(audit.actions()).containsExactly(ReconciliationConstants.AUDIT_MISMATCHED);
        assertThat(audit.last().tenantId()).isEqualTo(A);
        assertThat(audit.last().subjectId()).isEqualTo(run.id());
    }

    @Test
    void rerunningADayKeepsOneRunAndReplacesItsResults() {
        split(A, "ride-1", "100.00", DURING_DAY);

        assertThat(service.reconcileDay(A, DAY)).contains(ReconciliationRunStatus.MISMATCHED);
        assertThat(service.reconcileDay(A, DAY)).as("checked moments ago: not again").isEmpty();

        book(A, "ride-1", "100.00", "10.00", "POSTED", DURING_DAY);
        clock.move(Duration.ofHours(13));
        assertThat(service.reconcileDay(A, DAY)).contains(ReconciliationRunStatus.MATCHED);

        ReconciliationRun run = onlyRun(A);
        assertThat(run.attempts()).isEqualTo(2);
        assertThat(run.mismatches()).isZero();
        assertThat(count("sale_reconciliation_run")).isEqualTo(1);
        assertThat(count("sale_reconciliation_mismatch")).as("the earlier mismatch is replaced").isZero();
        assertThat(count("sale_reconciliation_vertical")).isEqualTo(1);
    }

    @Test
    void aDayClaimedByAnotherInstanceIsLeftAlone() {
        assertThat(store.claim(A, DAY, "other-run", NIGHT, NIGHT.plus(Duration.ofMinutes(30)), NIGHT.minus(Duration.ofHours(12)))).contains("other-run");

        assertThat(service.reconcileDay(A, DAY)).isEmpty();
    }

    @Test
    void organizationsAreKeptApart() {
        split(A, "ride-a", "100.00", DURING_DAY);
        book(A, "ride-a", "100.00", "10.00", "POSTED", DURING_DAY);
        split(B, "ride-b", "100.00", DURING_DAY);
        book(A, "ride-b", "100.00", "10.00", "POSTED", DURING_DAY);

        service.runNightly();

        ReconciliationRun runA = onlyRun(A);
        ReconciliationRun runB = onlyRun(B);
        assertThat(runA.franchiseEvents()).as("B's split is not A's").isEqualTo(1);
        assertThat(runB.status()).as("A's Wallet sale is not B's").isEqualTo(ReconciliationRunStatus.MISMATCHED);
        assertThat(service.run(B, runB.id(), new Paging.Query(0, 50)).mismatches().items()).singleElement()
                .satisfies(m -> assertThat(m.type()).isEqualTo(MismatchType.MISSING_IN_WALLET));
        assertThat(runA.status()).as("A also has ride-b, which A never split").isEqualTo(ReconciliationRunStatus.MISMATCHED);
        assertThatThrownBy(() -> service.run(B, runA.id(), new Paging.Query(0, 50))).isInstanceOf(FranchiseException.class);
    }

    @Test
    void whenWalletIsDownTheDayFailsAndIsRetriedTheNextNight() {
        split(A, "ride-1", "100.00", DURING_DAY);
        book(A, "ride-1", "100.00", "10.00", "POSTED", DURING_DAY);
        wallet.down = true;

        SaleReconciliationService.NightSummary first = service.runNightly();

        assertThat(first.failed()).isEqualTo(1);
        ReconciliationRun failed = onlyRun(A);
        assertThat(failed.status()).isEqualTo(ReconciliationRunStatus.FAILED);
        assertThat(failed.failureReason()).contains("wallet unavailable");
        assertThat(audit.actions()).containsExactly(ReconciliationConstants.AUDIT_FAILED);

        wallet.down = false;
        clock.move(Duration.ofDays(1));
        SaleReconciliationService.NightSummary next = service.runNightly();

        assertThat(next.checked()).as("the failed day and the new yesterday").isEqualTo(2);
        Paging.Result<ReconciliationRun> runs = service.runs(A, new Paging.Query(0, 20));
        assertThat(runs.items()).extracting(ReconciliationRun::businessDay).containsExactly(DAY.plusDays(1), DAY);
        ReconciliationRun retried = runs.items().get(1);
        assertThat(retried.status()).isEqualTo(ReconciliationRunStatus.MATCHED);
        assertThat(retried.attempts()).isEqualTo(2);
        assertThat(retried.failureReason()).isNull();
    }

    /** Wallet's SALE journals per organization, with a switch that makes every call fail as Wallet being down does. */
    private static final class FakeWallet implements WalletSaleJournals {
        private final Map<String, List<Object[]>> journals = new ConcurrentHashMap<>();
        volatile boolean down;

        void book(String tenant, Instant at, Sale sale) {
            journals.computeIfAbsent(tenant, t -> new ArrayList<>()).add(new Object[] {at, sale});
        }

        private List<Object[]> of(String tenant) {
            if (down) {
                throw new DownstreamUnavailableException("wallet", DownstreamUnavailableException.Reason.CIRCUIT_OPEN, null);
            }
            return journals.getOrDefault(tenant, List.of());
        }

        @Override
        public List<Sale> byEventIds(String tenantId, List<String> eventIds) {
            Collection<String> ids = eventIds;
            return of(tenantId).stream().map(j -> (Sale) j[1]).filter(s -> ids.contains(s.eventId())).toList();
        }

        @Override
        public List<Sale> postedBetween(String tenantId, Instant from, Instant to, int page, int size) {
            return of(tenantId).stream().filter(j -> !((Instant) j[0]).isBefore(from) && ((Instant) j[0]).isBefore(to))
                    .map(j -> (Sale) j[1]).skip((long) page * size).limit(size).toList();
        }
    }

    /** A clock the test moves forward. */
    private static final class MovableClock extends Clock {
        private Instant now;

        MovableClock(Instant now) {
            this.now = now;
        }

        void move(Duration by) {
            now = now.plus(by);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
