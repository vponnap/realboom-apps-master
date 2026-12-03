package com.railcab.wallet.application;

import com.railcab.wallet.application.view.ReconciliationRunView;
import com.railcab.wallet.domain.model.OutboxEvent;
import com.railcab.wallet.domain.model.ReconciliationMismatch;
import com.railcab.wallet.domain.model.ReconciliationRun;
import com.railcab.wallet.domain.model.ReconciliationStatus;
import com.railcab.wallet.domain.port.OutboxRepository;
import com.railcab.wallet.domain.port.ReconciliationRepository;
import com.railcab.wallet.domain.port.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.railcab.wallet.application.WalletApplicationConstants.*;

/**
 * Checks the ledger invariants (design section 8.4): every account's cached balance equals its entries, every
 * journal balances, all debits equal all credits, lot remainders add up to each wallet balance, HELD
 * allocations to each held balance, and each pending account holds exactly what the sales still PENDING parked in it. The checks read one consistent snapshot (REPEATABLE READ). A run is stored;
 * a failed run is logged and raises a {@code wallet-reconciliation-alert} event. Nothing is ever corrected.
 */
@Service
public class ReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);

    private final ReconciliationRepository repository;
    private final OutboxRepository outbox;
    private final SchedulerLock lock;
    private final WalletSettings settings;
    private final Clock clock;
    private final TransactionTemplate snapshot;
    private final TransactionTemplate write;

    public ReconciliationService(ReconciliationRepository repository, OutboxRepository outbox, SchedulerLock lock,
                                 WalletSettings settings, Clock clock, PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.outbox = outbox;
        this.lock = lock;
        this.settings = settings;
        this.clock = clock;
        this.snapshot = new TransactionTemplate(transactionManager);
        this.snapshot.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        this.snapshot.setReadOnly(true);
        this.write = new TransactionTemplate(transactionManager);
    }

    /** @return the run, or empty when another instance holds the lease */
    public Optional<ReconciliationRunView> runScheduled() {
        if (!lock.tryAcquire(LOCK_RECONCILIATION, settings.schedulerLease().toMillis())) {
            return Optional.empty();
        }
        try {
            return Optional.of(run());
        } finally {
            lock.release(LOCK_RECONCILIATION);
        }
    }

    /** Runs all checks once (also used by tests and operators). */
    public ReconciliationRunView run() {
        UUID id = UUID.randomUUID();
        Instant started = clock.instant();
        repository.insert(new ReconciliationRun(id, started, null, ReconciliationStatus.RUNNING, 0, List.of()));
        int accounts = 0;
        List<ReconciliationMismatch> mismatches = new ArrayList<>();
        try {
            Result result = snapshot.execute(status -> {
                List<ReconciliationMismatch> found = new ArrayList<>();
                found.addAll(repository.accountBalanceMismatches());
                found.addAll(repository.journalImbalances());
                found.addAll(repository.globalImbalance());
                found.addAll(repository.lotRemainderMismatches());
                found.addAll(repository.heldAllocationMismatches());
                found.addAll(repository.pendingSettlementMismatches());
                return new Result(repository.countAccounts(), found);
            });
            accounts = result.accounts();
            mismatches.addAll(result.mismatches());
        } catch (RuntimeException e) {
            log.error("wallet.reconciliation.error run={} reason={}", id, e.getClass().getSimpleName(), e);
            mismatches.add(new ReconciliationMismatch(MISMATCH_SYSTEM_ERROR, id.toString(), "completed",
                    e.getClass().getSimpleName()));
        }
        ReconciliationStatus status = mismatches.isEmpty() ? ReconciliationStatus.PASSED : ReconciliationStatus.FAILED;
        Instant finished = clock.instant();
        ReconciliationRun run = new ReconciliationRun(id, started, finished, status, accounts, List.copyOf(mismatches));
        write.executeWithoutResult(tx -> {
            repository.update(run);
            if (status == ReconciliationStatus.FAILED) {
                outbox.append(new OutboxEvent(UUID.randomUUID(), EVENT_RECONCILIATION_ALERT, id.toString(), id.toString(),
                        Metadata.of(KEY_SOURCE_SERVICE, SOURCE_SERVICE, KEY_EVENT_CODE, EVENT_RECONCILIATION_ALERT,
                                KEY_RUN_ID, id.toString(), KEY_MISMATCH_COUNT, mismatches.size(),
                                KEY_MISMATCHES, mismatches.stream().limit(50).map(m -> Metadata.of(
                                        "kind", m.kind(), "ref", m.ref(), "expected", m.expected(),
                                        "actual", m.actual())).toList()),
                        finished));
            }
        });
        if (status == ReconciliationStatus.FAILED) {
            log.error("wallet.reconciliation.failed run={} accounts={} mismatches={}", id, accounts, mismatches.size());
        } else {
            log.info("wallet.reconciliation.passed run={} accounts={}", id, accounts);
        }
        return ReconciliationRunView.of(run);
    }

    private record Result(int accounts, List<ReconciliationMismatch> mismatches) {
    }
}
