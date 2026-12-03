package com.railcab.wallet.application;

import com.railcab.wallet.application.port.WalletReadPort;
import com.railcab.wallet.domain.model.JournalType;
import com.railcab.wallet.domain.port.SchedulerLock;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * The one-time move of drivers' unspent wallet-ride earnings into their payout balance, run before Wallet becomes the source of
 * driver payouts (docs/FRANCHISE_ROLLOUT_TRACKER.md, R-04). A run moves a batch of drivers; the caller repeats it until
 * {@code more} is false. Each driver is moved under the key {@code earnings-transfer:<runId>:<driver>}, so repeating a run, or a run
 * that stopped half way, moves nothing twice; a later run id picks up earnings that arrived since.
 *
 * <p>{@link #runScheduled} is the same move done by the scheduled job (behind {@code railcab.wallet.earnings-transfer.enabled}):
 * one pass over every organization holding such earnings, under the {@code wallet-earnings-transfer} lease so one instance runs it,
 * with the same keys as the internal endpoint, so a manual run and the job with the same run id never move a driver twice.
 */
@Service
public class EarningsTransferUseCase {

    private static final Logger log = LoggerFactory.getLogger(EarningsTransferUseCase.class);

    /** What one run did. */
    public record TransferRun(String runId, List<String> movedDrivers, int journals, boolean more) {
    }

    /** What one scheduled pass did over all organizations: drivers looked at, journals posted or replayed, drivers that failed. */
    public record TransferPass(String runId, int tenants, int drivers, int journals, int failures) {
    }

    private final PostingService posting;
    private final WalletReadPort read;
    private final IdempotencyService idempotency;
    private final SchedulerLock lock;
    private final WalletSettings settings;

    public EarningsTransferUseCase(PostingService posting, WalletReadPort read, IdempotencyService idempotency, SchedulerLock lock,
                                   WalletSettings settings) {
        this.posting = posting;
        this.read = read;
        this.idempotency = idempotency;
        this.lock = lock;
        this.settings = settings;
    }

    public TransferRun run(CallerIdentity service, String correlationId, String runId, int limit) {
        String run = Inputs.required(runId, "runId");
        int batch = batchOf(limit);
        List<String> drivers = read.usersWithRideEarnings(service.tenantId(), batch);
        List<String> moved = new ArrayList<>();
        int journals = 0;
        for (String driver : drivers) {
            if (move(service, correlationId, run, driver)) {
                journals++;
                moved.add(driver);
            }
        }
        return new TransferRun(run, moved, journals, drivers.size() == batch);
    }

    /**
     * One scheduled pass: every organization, every driver with RIDE_EARNING credits once (keyset by driver id, so drivers whose
     * new credits arrived after their move under this run id are not looked at again and the pass always ends). A driver that
     * fails is logged and counted and the pass goes on; a repeat of the pass moves nothing twice.
     *
     * @return the pass, or empty when another instance holds the lease
     */
    public Optional<TransferPass> runScheduled(String runId, int limit) {
        String run = Inputs.required(runId, "runId");
        if (!lock.tryAcquire(WalletApplicationConstants.LOCK_EARNINGS_TRANSFER, settings.schedulerLease().toMillis())) {
            return Optional.empty();
        }
        try {
            return Optional.of(pass(run, batchOf(limit)));
        } finally {
            lock.release(WalletApplicationConstants.LOCK_EARNINGS_TRANSFER);
        }
    }

    private TransferPass pass(String run, int batch) {
        String correlationId = WalletApplicationConstants.EARNINGS_TRANSFER_CORRELATION_PREFIX + run + ":" + UUID.randomUUID();
        List<String> tenants = read.tenantsWithRideEarnings(WalletApplicationConstants.MAX_EARNINGS_TRANSFER_TENANTS);
        int drivers = 0;
        int journals = 0;
        int failures = 0;
        for (String tenant : tenants) {
            CallerIdentity service = new CallerIdentity(WalletApplicationConstants.EARNINGS_TRANSFER_JOB_USER,
                    WalletApplicationConstants.SERVICE_ROLE, List.of(WalletApplicationConstants.SERVICE_ROLE), null, tenant, true);
            String after = null;
            List<String> page;
            do {
                page = read.usersWithRideEarningsAfter(tenant, after, batch);
                for (String driver : page) {
                    drivers++;
                    try {
                        if (move(service, correlationId, run, driver)) {
                            journals++;
                        }
                    } catch (RuntimeException e) {
                        // a boundary: one driver's failure (lock timeout, a refused posting) must not stop the others
                        failures++;
                        log.warn("wallet.earnings-transfer.driver.failed runId={} tenant={} reason={}", run, tenant,
                                e.getClass().getSimpleName());
                    }
                }
                after = page.isEmpty() ? after : page.get(page.size() - 1);
            } while (page.size() == batch);
        }
        log.info("wallet.earnings-transfer.pass runId={} tenants={} drivers={} journals={} failures={}", run, tenants.size(), drivers,
                journals, failures);
        return new TransferPass(run, tenants.size(), drivers, journals, failures);
    }

    /** Moves one driver under the run's key; true when a journal was posted (or an earlier one replayed). */
    private boolean move(CallerIdentity service, String correlationId, String run, String driver) {
        String key = WalletApplicationConstants.EARNINGS_TRANSFER_KEY_PREFIX + run + ":" + driver;
        CommandContext ctx = CommandContext.of(service, key, idempotency.hash(JournalType.DRIVER_EARNINGS_TRANSFER, run, driver),
                correlationId);
        return posting.transferRideEarnings(ctx, driver).isPresent();
    }

    private static int batchOf(int limit) {
        return Math.min(WalletApplicationConstants.MAX_EARNINGS_TRANSFER_BATCH, Math.max(1, limit));
    }
}
