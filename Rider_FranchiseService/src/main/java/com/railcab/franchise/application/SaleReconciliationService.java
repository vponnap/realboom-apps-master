package com.railcab.franchise.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.audit.AuditRecorder;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.reconciliation.ReconciliationConstants;
import com.railcab.franchise.domain.reconciliation.ReconciliationRun;
import com.railcab.franchise.domain.reconciliation.ReconciliationRunStatus;
import com.railcab.franchise.domain.reconciliation.ReconciliationSettings;
import com.railcab.franchise.domain.reconciliation.SaleReconciler;
import com.railcab.franchise.domain.reconciliation.SaleReconciliationStore;
import com.railcab.franchise.domain.reconciliation.SaleSplit;
import com.railcab.franchise.domain.reconciliation.SplitLog;
import com.railcab.franchise.domain.reconciliation.WalletSaleJournals;

/**
 * The nightly Franchise-Wallet sale reconciliation (docs/FRANCHISE_PLAN.md, step 11). For every organization with recent ledger
 * entries (or a failed day to retry), each of the last {@code lookBackDays} UTC days, plus any day that failed recently, is claimed
 * under a lease (so several instances never check the same day at once) and compared: Franchise's split log of the day against
 * Wallet's SALE journals, per vertical and per sale. The result replaces the day's previous one, so rerunning a day is harmless.
 * Mismatches and failures are audited and logged; a day that failed (Wallet down) is retried the next night. One organization's or
 * one day's failure never stops the others.
 */
public class SaleReconciliationService implements SaleReconciliationUseCase {

    private static final Logger log = LoggerFactory.getLogger(SaleReconciliationService.class);
    /** Event ids per query on Franchise's own database. */
    private static final int LOCAL_BATCH = 1000;

    /** What one night did. */
    public record NightSummary(int organizations, int checked, int mismatched, int failed) {
    }

    private final SplitLog splitLog;
    private final WalletSaleJournals wallet;
    private final SaleReconciliationStore store;
    private final AuditRecorder audit;
    private final ReconciliationSettings settings;
    private final Clock clock;

    public SaleReconciliationService(SplitLog splitLog, WalletSaleJournals wallet, SaleReconciliationStore store, AuditRecorder audit,
                                     ReconciliationSettings settings, Clock clock) {
        this.splitLog = splitLog;
        this.wallet = wallet;
        this.store = store;
        this.audit = audit;
        this.settings = settings;
        this.clock = clock;
    }

    /** One night over every organization. */
    public NightSummary runNightly() {
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, ZoneOffset.UTC);
        Set<String> tenants = new TreeSet<>(splitLog.tenantsWithEntriesSince(startOf(today.minusDays(settings.lookBackDays())),
                settings.maxOrganizations()));
        tenants.addAll(store.tenantsWithFailedRuns(today.minusDays(settings.retryFailedDays()), settings.maxOrganizations()));
        int checked = 0;
        int mismatched = 0;
        int failed = 0;
        int organizations = 0;
        for (String tenant : tenants) {
            if (organizations == settings.maxOrganizations()) {
                break;
            }
            organizations++;
            try {
                for (LocalDate day : daysToCheck(tenant, today)) {
                    Optional<ReconciliationRunStatus> outcome = reconcileDay(tenant, day);
                    if (outcome.isPresent()) {
                        checked++;
                        mismatched += outcome.get() == ReconciliationRunStatus.MISMATCHED ? 1 : 0;
                        failed += outcome.get() == ReconciliationRunStatus.FAILED ? 1 : 0;
                    }
                }
            } catch (RuntimeException e) {
                log.warn("franchise.sale-reconciliation.organization-failed tenant={} reason={}", tenant, e.getMessage());
            }
        }
        return new NightSummary(organizations, checked, mismatched, failed);
    }

    /** Yesterday and the days before it within the look-back, then any recently failed day, oldest first. */
    List<LocalDate> daysToCheck(String tenantId, LocalDate today) {
        Set<LocalDate> days = new TreeSet<>();
        for (int back = 1; back <= settings.lookBackDays(); back++) {
            days.add(today.minusDays(back));
        }
        for (LocalDate day : store.failedDays(tenantId, today.minusDays(settings.retryFailedDays()))) {
            if (day.isBefore(today)) {
                days.add(day);
            }
        }
        return new ArrayList<>(days);
    }

    /**
     * Checks one organization's day unless another instance holds it or it was checked recently.
     *
     * @return how the check ended; empty when it was not this caller's to check
     */
    public Optional<ReconciliationRunStatus> reconcileDay(String tenantId, LocalDate day) {
        Instant now = clock.instant();
        Optional<String> claimed = store.claim(tenantId, day, UUID.randomUUID().toString(), now, now.plus(settings.lease()),
                now.minus(settings.recheckAfter()));
        if (claimed.isEmpty()) {
            return Optional.empty();
        }
        String runId = claimed.get();
        SaleReconciler.Result result;
        try {
            result = check(tenantId, day);
        } catch (RuntimeException e) {
            // Wallet down or a read failing: the day stays FAILED and is retried the next night.
            String reason = e.getClass().getSimpleName() + ": " + e.getMessage();
            store.fail(tenantId, runId, reason, clock.instant());
            audit.record(new AuditRecorder.Change(tenantId, ReconciliationConstants.JOB_ACTOR, ReconciliationConstants.AUDIT_FAILED,
                    ReconciliationConstants.AUDIT_SUBJECT, runId, null, Map.of("businessDay", day.toString(), "reason", reason)));
            log.warn("franchise.sale-reconciliation.failed tenant={} day={} reason={}", tenantId, day, reason);
            return Optional.of(ReconciliationRunStatus.FAILED);
        }
        store.complete(tenantId, runId, result, settings.maxStoredMismatches(), clock.instant());
        if (result.agrees()) {
            return Optional.of(ReconciliationRunStatus.MATCHED);
        }
        Map<String, Integer> byType = new TreeMap<>();
        result.mismatches().forEach(m -> byType.merge(m.type().name(), 1, Integer::sum));
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("businessDay", day.toString());
        after.put("mismatches", result.mismatches().size());
        after.put("byType", byType);
        audit.record(new AuditRecorder.Change(tenantId, ReconciliationConstants.JOB_ACTOR, ReconciliationConstants.AUDIT_MISMATCHED,
                ReconciliationConstants.AUDIT_SUBJECT, runId, null, after));
        log.warn("franchise.sale-reconciliation.mismatched tenant={} day={} mismatches={} byType={}", tenantId, day,
                result.mismatches().size(), byType);
        return Optional.of(ReconciliationRunStatus.MISMATCHED);
    }

    /** Compares the day's split log with Wallet's SALE journals. */
    SaleReconciler.Result check(String tenantId, LocalDate day) {
        Instant from = startOf(day);
        Instant to = startOf(day.plusDays(1));
        boolean truncated = false;

        // Franchise: the day's original entries, grouped per sale (an event cut off by the limit is left out, not half-compared).
        int entryLimit = settings.maxEventsPerDay() * 10;
        List<LedgerEntry> entries = new ArrayList<>(splitLog.originalsPostedBetween(tenantId, from, to, entryLimit + 1));
        if (entries.size() > entryLimit) {
            truncated = true;
            String cut = entries.get(entryLimit).eventId();
            entries.removeIf(e -> e.eventId().equals(cut));
        }
        Map<String, List<LedgerEntry>> byEvent = new LinkedHashMap<>();
        for (LedgerEntry entry : entries) {
            if (byEvent.size() == settings.maxEventsPerDay() && !byEvent.containsKey(entry.eventId())) {
                truncated = true;
                break;
            }
            byEvent.computeIfAbsent(entry.eventId(), id -> new ArrayList<>()).add(entry);
        }
        List<String> ids = new ArrayList<>(byEvent.keySet());
        Set<String> reversed = new HashSet<>();
        for (List<String> batch : batches(ids, LOCAL_BATCH)) {
            reversed.addAll(splitLog.reversed(tenantId, batch));
        }
        List<SaleSplit> franchiseOfDay = new ArrayList<>();
        byEvent.forEach((id, originals) -> franchiseOfDay.add(SaleSplit.fromLedger(originals, reversed.contains(id))));

        // Wallet: the journals of those sales (any day), then every journal posted on the day.
        Map<String, SaleSplit> walletById = new HashMap<>();
        for (List<String> batch : batches(ids, ReconciliationConstants.LOOKUP_BATCH)) {
            wallet.byEventIds(tenantId, batch).forEach(sale -> walletById.put(sale.eventId(), SaleSplit.fromWallet(sale)));
        }
        List<SaleSplit> walletOfDay = new ArrayList<>();
        for (int page = 0; ; page++) {
            List<WalletSaleJournals.Sale> sales = wallet.postedBetween(tenantId, from, to, page, settings.walletPageSize());
            sales.forEach(sale -> walletOfDay.add(SaleSplit.fromWallet(sale)));
            if (sales.size() < settings.walletPageSize()) {
                break;
            }
            if (walletOfDay.size() >= settings.maxEventsPerDay()) {
                truncated = true;
                break;
            }
        }

        // Wallet journals of the day that are not among the day's sales: split by Franchise on another day, or missing there.
        List<String> walletOnly = walletOfDay.stream().map(SaleSplit::eventId).filter(id -> !byEvent.containsKey(id)).toList();
        Set<String> elsewhere = new HashSet<>();
        for (List<String> batch : batches(walletOnly, LOCAL_BATCH)) {
            splitLog.originalsOf(tenantId, batch).forEach(entry -> elsewhere.add(entry.eventId()));
        }
        return SaleReconciler.reconcile(franchiseOfDay, walletById, walletOfDay, elsewhere, truncated);
    }

    @Override
    public Paging.Result<ReconciliationRun> runs(String tenantId, Paging.Query page) {
        return store.runs(tenantId, page);
    }

    @Override
    public RunDetail run(String tenantId, String runId, Paging.Query mismatchPage) {
        ReconciliationRun run = store.run(tenantId, runId).orElseThrow(() -> FranchiseException.notFound("Reconciliation run not found"));
        return new RunDetail(run, store.verticals(tenantId, runId), store.mismatches(tenantId, runId, mismatchPage));
    }

    private static Instant startOf(LocalDate day) {
        return day.atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private static List<List<String>> batches(List<String> ids, int size) {
        List<List<String>> out = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += size) {
            out.add(ids.subList(i, Math.min(ids.size(), i + size)));
        }
        return out;
    }
}
