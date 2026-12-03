package com.railcab.train.admin.dashboard.rollup;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.railcab.train.admin.dashboard.AdminDashboardConstants;

/**
 * Keeps the stored daily dashboard numbers in step with the bookings. A day is recomputed from the bookings themselves (never
 * adjusted by a running counter), so a missed or repeated run cannot make a number drift: running it again gives the same answer.
 * A booking's day is fixed when it is created, so only the latest days are recomputed regularly; the whole window is rebuilt
 * once a night and when the table is found to hold fewer days than the longest chart asks for. PostgreSQL only, like the
 * aggregator and the store it uses (decided by the same property, not by which beans exist: a bean condition on a scanned
 * class depends on scan order, and in Mongo mode left the job without this service so the service did not start).
 */
@Service
@ConditionalOnProperty(prefix = "railcab.train.persistence", name = "type", havingValue = "postgres")
public class TrainDashboardRollupService {

    private static final Logger log = LoggerFactory.getLogger(TrainDashboardRollupService.class);

    private final BookingDayAggregator aggregator;
    private final TrainDailyStatsStore store;
    private final Clock clock;
    private final ZoneId zone;

    /**
     * @param aggregator counts bookings per day from the bookings
     * @param store      the stored daily numbers
     * @param clock      source of "now"
     * @param zone       the zone that defines a calendar day (property {@code railcab.train.admin.zone})
     */
    public TrainDashboardRollupService(BookingDayAggregator aggregator, TrainDailyStatsStore store, Clock clock,
            @Value("${railcab.train.admin.zone:" + AdminDashboardConstants.DEFAULT_ZONE + "}") String zone) {
        this.aggregator = aggregator;
        this.store = store;
        this.clock = clock;
        this.zone = ZoneId.of(zone);
    }

    /** Today, in the service's zone. */
    public LocalDate today() {
        return LocalDate.now(clock.withZone(zone));
    }

    /**
     * Recomputes every day of the range for every organization that has bookings (or stored numbers) in it, writing zero for a day
     * with none. Safe to run at any time and any number of times.
     *
     * @param from first day, inclusive
     * @param to   last day, inclusive
     * @return how many day rows were written
     */
    public int rebuild(LocalDate from, LocalDate to) {
        Map<String, Map<LocalDate, DailyBookingStat>> found = new HashMap<>();
        aggregator.aggregate(from, to).forEach((tenant, days) -> {
            Map<LocalDate, DailyBookingStat> byDay = new HashMap<>();
            days.forEach(stat -> byDay.put(stat.day(), stat));
            found.put(tenant, byDay);
        });
        Set<String> tenants = new LinkedHashSet<>(found.keySet());
        tenants.addAll(store.tenantKeys(from, to));
        int written = 0;
        for (String tenant : tenants) {
            Map<LocalDate, DailyBookingStat> byDay = found.getOrDefault(tenant, Map.of());
            for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
                DailyBookingStat stat = byDay.get(day);
                store.upsert(tenant, stat == null ? new DailyBookingStat(day, 0, BigDecimal.ZERO)
                        : new DailyBookingStat(day, stat.bookings(), nz(stat.revenue()).setScale(2, RoundingMode.HALF_UP)));
                written++;
            }
        }
        return written;
    }

    /** The regular run: the latest days, which are the only ones that can still change. */
    public int rebuildRecent() {
        LocalDate today = today();
        return rebuild(today.minusDays(RollupConstants.RECENT_DAYS - 1L), today);
    }

    /** The whole window the longest chart reads. */
    public int rebuildAll() {
        LocalDate today = today();
        return rebuild(today.minusDays(RollupConstants.ROLLUP_DAYS - 1L), today);
    }

    /**
     * Fills the whole window when the table holds fewer days than the longest chart needs (a new table, or a deployment that has just
     * been given this feature); does nothing once the oldest stored day reaches back far enough.
     *
     * @return true when a rebuild ran
     */
    public boolean backfillIfNeeded() {
        LocalDate wanted = today().minusDays(RollupConstants.ROLLUP_DAYS - 1L);
        Optional<LocalDate> oldest = store.oldestDay();
        if (oldest.isPresent() && !oldest.get().isAfter(wanted)) {
            return false;
        }
        int written = rebuildAll();
        log.info("train.dashboard.rollup.backfilled days={} rows={}", RollupConstants.ROLLUP_DAYS, written);
        return true;
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
