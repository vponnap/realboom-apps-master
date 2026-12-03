package com.railcab.wallet.application;

import com.railcab.wallet.application.view.WalletTrendView;
import com.railcab.wallet.domain.model.DailyJournalStat;
import com.railcab.wallet.domain.port.JournalDayAggregator;
import com.railcab.wallet.domain.port.SchedulerLock;
import com.railcab.wallet.domain.port.WalletDailyStatsStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntSupplier;

/**
 * The dashboard's daily ledger numbers: keeps them stored and answers the trend from them. A day is recomputed from the journals
 * themselves (never adjusted by a running counter), so a missed or repeated run cannot make a number drift. The ledger is
 * append-only, so a posted journal never moves to another day: only the latest days are recomputed regularly, the whole window once
 * a night. The trend reads the stored past days in one indexed query and counts today from the journals; when the store cannot
 * answer every past day it counts the whole period from the journals, which gives the same figures, only slower.
 */
@Service
public class WalletTrendService {

    private static final Logger log = LoggerFactory.getLogger(WalletTrendService.class);

    private final JournalDayAggregator aggregator;
    private final WalletDailyStatsStore store;
    private final SchedulerLock lock;
    private final WalletSettings settings;
    private final Clock clock;
    private final ZoneId zone;

    public WalletTrendService(JournalDayAggregator aggregator, WalletDailyStatsStore store, SchedulerLock lock, WalletSettings settings,
                              Clock clock, @Value("${railcab.wallet.stats.zone:" + WalletTrendConstants.DEFAULT_ZONE + "}") String zone) {
        this.aggregator = aggregator;
        this.store = store;
        this.lock = lock;
        this.settings = settings;
        this.clock = clock;
        this.zone = ZoneId.of(zone);
    }

    /** Today, in the zone that defines a calendar day. */
    public LocalDate today() {
        return LocalDate.now(clock.withZone(zone));
    }

    // ---- the rollup -------------------------------------------------------------------------------------------------------------

    /**
     * Recomputes every day of the range for every organization that has journals (or stored figures) in it; a day with none is
     * stored with zero totals so a reader can tell it was computed. Safe to run at any time and any number of times.
     *
     * @return how many day rows were written
     */
    public int rebuild(LocalDate from, LocalDate to) {
        Map<String, Map<LocalDate, List<DailyJournalStat>>> found = new HashMap<>();
        aggregator.aggregate(from, to, zone).forEach((tenant, stats) -> {
            Map<LocalDate, List<DailyJournalStat>> byDay = new HashMap<>();
            stats.forEach(stat -> byDay.computeIfAbsent(stat.day(), day -> new ArrayList<>()).add(stat));
            found.put(tenant, byDay);
        });
        Set<String> tenants = new LinkedHashSet<>(found.keySet());
        tenants.addAll(store.tenantIds(from, to));
        int written = 0;
        for (String tenant : tenants) {
            Map<LocalDate, List<DailyJournalStat>> byDay = found.getOrDefault(tenant, Map.of());
            for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
                store.replaceDay(tenant, day, withTotals(day, byDay.getOrDefault(day, List.of())));
                written++;
            }
        }
        return written;
    }

    /** The latest days, the only ones a regular run needs. */
    public int rebuildRecent() {
        LocalDate today = today();
        return rebuild(today.minusDays(WalletTrendConstants.RECENT_DAYS - 1L), today);
    }

    /** The whole window the longest trend reads. */
    public int rebuildAll() {
        LocalDate today = today();
        return rebuild(today.minusDays(WalletTrendConstants.MAX_DAYS - 1L), today);
    }

    /** Fills the whole window when the table holds fewer days than the longest trend needs. @return true when it ran */
    public boolean backfillIfNeeded() {
        LocalDate wanted = today().minusDays(WalletTrendConstants.MAX_DAYS - 1L);
        Optional<LocalDate> oldest = store.oldestDay();
        if (oldest.isPresent() && !oldest.get().isAfter(wanted)) {
            return false;
        }
        int written = rebuildAll();
        log.info("wallet.daily-stats.backfilled days={} rows={}", WalletTrendConstants.MAX_DAYS, written);
        return true;
    }

    /** One scheduled run under the lease, so only one instance does it. @return rows written, or 0 when the lease is taken */
    public int runScheduledRecent() {
        return underLease(this::rebuildRecent);
    }

    public int runScheduledAll() {
        return underLease(this::rebuildAll);
    }

    public int runScheduledBackfill() {
        return underLease(() -> backfillIfNeeded() ? 1 : 0);
    }

    private int underLease(IntSupplier work) {
        if (!lock.tryAcquire(WalletTrendConstants.LOCK_DAILY_STATS, settings.schedulerLease().toMillis())) {
            return 0;
        }
        try {
            return work.getAsInt();
        } finally {
            lock.release(WalletTrendConstants.LOCK_DAILY_STATS);
        }
    }

    // ---- the trend ------------------------------------------------------------------------------------------------------------

    /**
     * The ledger activity of the last {@code days} days (clamped to the supported range) for one organization.
     */
    public WalletTrendView trend(String tenantId, int days) {
        int n = Math.max(WalletTrendConstants.MIN_DAYS, Math.min(WalletTrendConstants.MAX_DAYS, days));
        LocalDate today = today();
        LocalDate start = today.minusDays(n - 1L);

        List<DailyJournalStat> stored = store.read(tenantId, start, today.minusDays(1));
        Set<LocalDate> computed = new HashSet<>();
        stored.stream().filter(DailyJournalStat::isTotal).forEach(stat -> computed.add(stat.day()));
        boolean fromStore = computed.size() >= n - 1;

        List<DailyJournalStat> rows = new ArrayList<>();
        if (fromStore) {
            stored.stream().filter(stat -> !stat.isTotal()).forEach(rows::add);
        }
        LocalDate liveFrom = fromStore ? today : start;
        rows.addAll(aggregator.aggregate(liveFrom, today, zone).getOrDefault(tenantId, List.of()));
        return toView(rows, start, today);
    }

    private static WalletTrendView toView(List<DailyJournalStat> rows, LocalDate start, LocalDate end) {
        List<LocalDate> days = new ArrayList<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            days.add(day);
        }
        Map<String, Map<LocalDate, DailyJournalStat>> byType = new LinkedHashMap<>();
        rows.forEach(stat -> byType.computeIfAbsent(stat.journalType(), type -> new HashMap<>()).merge(stat.day(), stat,
                (a, b) -> new DailyJournalStat(a.day(), a.journalType(), a.journals() + b.journals(), a.amount().add(b.amount()))));
        List<Map.Entry<String, Map<LocalDate, DailyJournalStat>>> busiest = new ArrayList<>(byType.entrySet());
        busiest.sort(Comparator.comparing((Map.Entry<String, Map<LocalDate, DailyJournalStat>> e) -> total(e.getValue())).reversed()
                .thenComparing(Map.Entry::getKey));
        List<WalletTrendView.Series> series = new ArrayList<>();
        for (Map.Entry<String, Map<LocalDate, DailyJournalStat>> entry : busiest.subList(0, Math.min(WalletTrendConstants.SERIES_LIMIT, busiest.size()))) {
            List<BigDecimal> amounts = new ArrayList<>();
            List<Long> counts = new ArrayList<>();
            for (LocalDate day : days) {
                DailyJournalStat stat = entry.getValue().get(day);
                amounts.add(stat == null ? BigDecimal.ZERO.setScale(2) : stat.amount().setScale(2, RoundingMode.HALF_UP));
                counts.add(stat == null ? 0L : stat.journals());
            }
            series.add(new WalletTrendView.Series(entry.getKey(), amounts, counts));
        }
        return new WalletTrendView(days, series);
    }

    private static BigDecimal total(Map<LocalDate, DailyJournalStat> byDay) {
        return byDay.values().stream().map(DailyJournalStat::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static List<DailyJournalStat> withTotals(LocalDate day, List<DailyJournalStat> types) {
        List<DailyJournalStat> out = new ArrayList<>();
        long journals = 0;
        BigDecimal amount = BigDecimal.ZERO;
        for (DailyJournalStat stat : types) {
            out.add(new DailyJournalStat(day, stat.journalType(), stat.journals(), stat.amount().setScale(2, RoundingMode.HALF_UP)));
            journals += stat.journals();
            amount = amount.add(stat.amount());
        }
        out.add(new DailyJournalStat(day, DailyJournalStat.ALL_TYPES, journals, amount.setScale(2, RoundingMode.HALF_UP)));
        return out;
    }
}
