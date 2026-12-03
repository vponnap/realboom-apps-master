package com.rider.rideservice.admin.trend;



import com.rider.rideservice.shared.DefaultCurrency;
import com.rider.rideservice.shared.Money;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The admin dashboard's daily ride numbers: keeps them stored and answers the trend from them. A day is recomputed from the rides
 * themselves (never adjusted by a running counter), so a missed or repeated run cannot make a number drift. A ride's day is fixed
 * when it is created, but its status changes afterwards, so the latest days are recomputed regularly and the whole window once a
 * night. The trend reads the stored past days in one indexed query and counts today from the rides; when the store cannot answer
 * every past day it counts the whole period from the rides, which gives the same figures, only slower.
 *
 * <p>The day is the calendar day of the injected clock's zone, which is the legacy business zone {@code created_at} is written in.
 */
@Service
public class RideTrendService {

    private static final Logger log = LoggerFactory.getLogger(RideTrendService.class);

    private final RideDayAggregator aggregator;
    private final RideDailyStatsStore store;
    private final Clock clock;
    private final DefaultCurrency currency;

    /**
     * @param aggregator counts rides per day from the rides
     * @param store      the stored daily numbers
     * @param clock      source of "now", pinned to the business zone
     * @param currency   the currency the revenue is recorded in ({@code rider.ride.currency})
     */
    public RideTrendService(RideDayAggregator aggregator, RideDailyStatsStore store, Clock clock, DefaultCurrency currency) {
        this.aggregator = aggregator;
        this.store = store;
        this.clock = clock;
        this.currency = currency;
    }

    /** Today, in the business zone. */
    public LocalDate today() {
        return LocalDate.now(clock);
    }

    // ---- the rollup -------------------------------------------------------------------------------------------------------------

    /**
     * Recomputes every day of the range for every organization that has rides (or stored numbers) in it, writing zeros for a day
     * with none. Safe to run at any time and any number of times.
     *
     * @param from first day, inclusive
     * @param to   last day, inclusive
     * @return how many day rows were written
     */
    public int rebuild(LocalDate from, LocalDate to) {
        Map<String, Map<LocalDate, DailyRideStat>> found = new HashMap<>();
        aggregator.aggregate(from, to, true, null).forEach((tenant, days) -> {
            Map<LocalDate, DailyRideStat> byDay = new HashMap<>();
            days.forEach(stat -> byDay.put(stat.day(), stat));
            found.put(tenant, byDay);
        });
        Set<String> tenants = new LinkedHashSet<>(found.keySet());
        tenants.addAll(store.tenantKeys(from, to));
        int written = 0;
        for (String tenant : tenants) {
            Map<LocalDate, DailyRideStat> byDay = found.getOrDefault(tenant, Map.of());
            for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
                DailyRideStat stat = byDay.get(day);
                store.upsert(tenant, stat == null ? DailyRideStat.empty(day) : scaled(stat));
                written++;
            }
        }
        return written;
    }

    /** The regular run: the latest days, which are the only ones that can still change. */
    public int rebuildRecent() {
        LocalDate today = today();
        return rebuild(today.minusDays(RideTrendConstants.RECENT_DAYS - 1L), today);
    }

    /** The whole window the longest trend reads. */
    public int rebuildAll() {
        LocalDate today = today();
        return rebuild(today.minusDays(RideTrendConstants.MAX_DAYS - 1L), today);
    }

    /**
     * Fills the whole window when the table holds fewer days than the longest trend needs (a new table, or a deployment that has
     * just been given this feature); does nothing once the oldest stored day reaches back far enough.
     *
     * @return true when a rebuild ran
     */
    public boolean backfillIfNeeded() {
        LocalDate wanted = today().minusDays(RideTrendConstants.MAX_DAYS - 1L);
        Optional<LocalDate> oldest = store.oldestDay();
        if (oldest.isPresent() && !oldest.get().isAfter(wanted)) {
            return false;
        }
        int written = rebuildAll();
        log.info("ride.daily-stats.backfilled days={} rows={}", RideTrendConstants.MAX_DAYS, written);
        return true;
    }

    // ---- the trend --------------------------------------------------------------------------------------------------------------

    /**
     * One row per day, oldest first, today last; a day without rides is a row of zeros. Limited to what the caller may see.
     *
     * @param days         how many days, today included; clamped to 1..{@link RideTrendConstants#MAX_DAYS}, 30 when null
     * @param unrestricted true for a caller that is not limited to one organization
     * @param tenantId     the caller's organization when limited (null: unowned rides only)
     */
    public List<RideTrendPoint> trend(Integer days, boolean unrestricted, String tenantId) {
        int count = days == null ? RideTrendConstants.DEFAULT_DAYS : Math.min(Math.max(days, 1), RideTrendConstants.MAX_DAYS);
        LocalDate today = today();
        LocalDate from = today.minusDays(count - 1L);
        Map<LocalDate, DailyRideStat> byDay = new HashMap<>();
        int pastDays = count - 1;
        List<DailyRideStat> stored = pastDays == 0 ? List.of() : store.read(unrestricted, tenantId, from, today.minusDays(1));
        if (stored.size() >= pastDays) {
            stored.forEach(stat -> byDay.put(stat.day(), stat));
            addLive(byDay, today, today, unrestricted, tenantId);
        } else {
            log.debug("ride.daily-stats.incomplete stored={} wanted={} reading rides", stored.size(), pastDays);
            addLive(byDay, from, today, unrestricted, tenantId);
        }
        List<RideTrendPoint> points = new ArrayList<>(count);
        for (LocalDate day = from; !day.isAfter(today); day = day.plusDays(1)) {
            DailyRideStat stat = byDay.getOrDefault(day, DailyRideStat.empty(day));
            points.add(new RideTrendPoint(day.toString(), stat.requested(), stat.completed(), stat.cancelled(),
                    Money.ofNullable(scaled(stat).revenue(), currency.currency())));
        }
        return points;
    }

    /** Counts the range from the rides and adds the organizations' figures of each day together into {@code into}. */
    private void addLive(Map<LocalDate, DailyRideStat> into, LocalDate from, LocalDate to, boolean unrestricted, String tenantId) {
        aggregator.aggregate(from, to, unrestricted, tenantId).values().forEach(days -> days.forEach(stat -> into.merge(stat.day(), stat,
                (a, b) -> new DailyRideStat(a.day(), a.requested() + b.requested(), a.completed() + b.completed(),
                        a.cancelled() + b.cancelled(), nz(a.revenue()).add(nz(b.revenue()))))));
    }

    private static DailyRideStat scaled(DailyRideStat stat) {
        return new DailyRideStat(stat.day(), stat.requested(), stat.completed(), stat.cancelled(),
                nz(stat.revenue()).setScale(RideTrendConstants.REVENUE_SCALE, RoundingMode.HALF_UP));
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
