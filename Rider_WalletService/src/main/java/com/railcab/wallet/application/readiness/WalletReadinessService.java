package com.railcab.wallet.application.readiness;

import com.railcab.wallet.application.port.WalletReadinessPort;
import com.railcab.wallet.domain.model.WalletApp;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static com.railcab.wallet.application.readiness.ReadinessConstants.*;

/**
 * Use case behind {@code GET /api/v1/wallet/internal/readiness}: reads the wallet's readiness facts for one application
 * and one organization and turns them into checks ({@link WalletReadinessRules}). Read-only.
 *
 * <p>An application code outside the Rider_UAM catalogue is NOT_APPLICABLE for every check (never an error). For a
 * catalogue code the four facts are read in parallel on a small bounded pool of virtual threads, all within one overall
 * time budget: a fact that fails, is refused by the full pool, or is not read in time becomes UNKNOWN for the checks that
 * need it only, with a WARN log that names the fact and the reason but carries no data. A missing configuration is never
 * an exception: it is a FAIL.
 */
public class WalletReadinessService implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(WalletReadinessService.class);

    private final WalletReadinessPort port;
    private final Clock clock;
    private final ReadinessSettings settings;
    private final ThreadPoolExecutor executor;

    public WalletReadinessService(WalletReadinessPort port, Clock clock, ReadinessSettings settings) {
        this.port = port;
        this.clock = clock;
        this.settings = settings;
        this.executor = new ThreadPoolExecutor(settings.maxConcurrency(), settings.maxConcurrency(), 0L,
                TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(settings.queueCapacity()),
                Thread.ofVirtual().name(THREAD_NAME_PREFIX, 0).factory(), new ThreadPoolExecutor.AbortPolicy());
    }

    /**
     * @param applicationCode a Rider_UAM application code (trimmed, not blank: the web adapter validates)
     * @param tenantId        the organization the facts are read for; every organization-owned query filters on it
     * @return the report; never throws for a missing configuration
     */
    public ReadinessReport evaluate(String applicationCode, String tenantId) {
        Instant evaluatedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        if (!APPLICATION_CODES.contains(applicationCode)) {
            return new ReadinessReport(SERVICE, applicationCode, tenantId, evaluatedAt,
                    WalletReadinessRules.notApplicable());
        }
        long deadline = System.nanoTime() + settings.timeBudget().toNanos();
        Future<Optional<WalletApp>> app = submit(() -> port.findApp(applicationCode));
        Future<Boolean> treasury = submit(() -> port.treasuryConfigured(tenantId, applicationCode));
        Future<WalletReadinessPort.SystemAccounts> accounts = submit(() -> port.systemAccounts(tenantId, applicationCode));
        WalletReadinessFacts facts = new WalletReadinessFacts(
                await(FACT_APP, applicationCode, app, deadline),
                await(FACT_TREASURY, applicationCode, treasury, deadline),
                await(FACT_SYSTEM_ACCOUNTS, applicationCode, accounts, deadline));
        List<ReadinessCheck> checks = WalletReadinessRules.evaluate(applicationCode, facts);
        return new ReadinessReport(SERVICE, applicationCode, tenantId, evaluatedAt, checks);
    }

    /** Stops the worker pool when the application context closes. */
    @Override
    public void close() {
        executor.shutdownNow();
    }

    private <T> Future<T> submit(Callable<T> query) {
        try {
            return executor.submit(query);
        } catch (RejectedExecutionException e) {
            return null;
        }
    }

    private <T> ReadinessFact<T> await(String fact, String applicationCode, Future<T> future, long deadline) {
        if (future == null) {
            return unknown(fact, applicationCode, REASON_BUSY, null);
        }
        try {
            long remaining = Math.max(0L, deadline - System.nanoTime());
            return ReadinessFact.of(future.get(remaining, TimeUnit.NANOSECONDS));
        } catch (TimeoutException e) {
            future.cancel(true);
            return unknown(fact, applicationCode, REASON_TIMEOUT, null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            future.cancel(true);
            return unknown(fact, applicationCode, REASON_INTERRUPTED, null);
        } catch (ExecutionException e) {
            return unknown(fact, applicationCode, REASON_ERROR, e.getCause());
        }
    }

    private static <T> ReadinessFact<T> unknown(String fact, String applicationCode, String reason, Throwable cause) {
        // No data in the log: the fact, the application code and the exception type only (never a message or SQL).
        log.warn("wallet.readiness.fact-unavailable fact={} application={} reason={} error={}", fact, applicationCode,
                reason, cause == null ? "-" : cause.getClass().getSimpleName());
        return ReadinessFact.unknown(reason);
    }
}
