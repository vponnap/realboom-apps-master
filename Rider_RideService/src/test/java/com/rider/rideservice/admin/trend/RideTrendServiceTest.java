package com.rider.rideservice.admin.trend;


import com.rider.rideservice.shared.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/** The rollup is rebuilt from the rides, the trend reads stored past days plus live today, and one organization never sees another's. */
class RideTrendServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 5);
    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private FakeAggregator aggregator;
    private FakeStore store;
    private RideTrendService service;

    @BeforeEach
    void setUp() {
        aggregator = new FakeAggregator();
        store = new FakeStore();
        // 23:30 IST on the 5th is still the 5th in the business zone (and the 5th 18:00 UTC)
        Clock clock = Clock.fixed(Instant.parse("2026-11-05T18:00:00Z"), IST);
        service = new RideTrendService(aggregator, store, clock, () -> "INR");
    }

    private static DailyRideStat stat(LocalDate day, long requested, long completed, long cancelled, String revenue) {
        return new DailyRideStat(day, requested, completed, cancelled, new BigDecimal(revenue));
    }

    @Test
    void todayIsTheDayOfTheBusinessZone() {
        assertThat(service.today()).isEqualTo(TODAY);
    }

    @Test
    void rebuildWritesEveryDayOfTheRangeForEveryOrganizationWithZerosWhereThereAreNoRides() {
        aggregator.add("org-a", stat(TODAY.minusDays(1), 4, 3, 1, "250.5"));
        store.rows.put("org-b|" + TODAY.minusDays(2), stat(TODAY.minusDays(2), 9, 9, 0, "10"));

        int written = service.rebuild(TODAY.minusDays(2), TODAY);

        assertThat(written).isEqualTo(6);
        assertThat(store.rows.get("org-a|" + TODAY.minusDays(1))).isEqualTo(stat(TODAY.minusDays(1), 4, 3, 1, "250.50"));
        assertThat(store.rows.get("org-a|" + TODAY)).isEqualTo(DailyRideStat.empty(TODAY));
        assertThat(store.rows.get("org-b|" + TODAY.minusDays(2))).isEqualTo(DailyRideStat.empty(TODAY.minusDays(2)));
    }

    @Test
    void rebuildingTwiceGivesTheSameRowsInsteadOfAddingUp() {
        aggregator.add("", stat(TODAY, 2, 1, 1, "80"));
        service.rebuild(TODAY, TODAY);
        Map<String, DailyRideStat> first = new LinkedHashMap<>(store.rows);

        service.rebuild(TODAY, TODAY);

        assertThat(store.rows).isEqualTo(first);
        assertThat(store.rows.get("|" + TODAY).requested()).isEqualTo(2);
    }

    @Test
    void theRegularRunCoversTodayAndYesterdayAndTheNightlyRunTheWholeWindow() {
        aggregator.add("", stat(TODAY, 1, 0, 0, "0"));

        assertThat(service.rebuildRecent()).isEqualTo(RideTrendConstants.RECENT_DAYS);
        assertThat(aggregator.lastFrom).isEqualTo(TODAY.minusDays(1));

        store.rows.clear();
        assertThat(service.rebuildAll()).isEqualTo(RideTrendConstants.MAX_DAYS);
        assertThat(aggregator.lastFrom).isEqualTo(TODAY.minusDays(RideTrendConstants.MAX_DAYS - 1L));
        assertThat(aggregator.lastTo).isEqualTo(TODAY);
    }

    @Test
    void backfillRunsOnAnEmptyOrShortTableAndNotOnceTheWindowIsCovered() {
        aggregator.add("", stat(TODAY, 1, 1, 0, "5"));
        assertThat(service.backfillIfNeeded()).isTrue();
        assertThat(store.oldestDay()).contains(TODAY.minusDays(89));

        assertThat(service.backfillIfNeeded()).isFalse();

        store.rows.clear();
        store.rows.put("|" + TODAY.minusDays(10), DailyRideStat.empty(TODAY.minusDays(10)));
        assertThat(service.backfillIfNeeded()).isTrue();
    }

    @Test
    void trendIsZeroFilledOldestFirstWithTodayLastAndFromStoredPastDaysPlusLiveToday() {
        store.rows.put("|" + TODAY.minusDays(2), stat(TODAY.minusDays(2), 5, 4, 1, "400"));
        store.rows.put("|" + TODAY.minusDays(1), DailyRideStat.empty(TODAY.minusDays(1)));
        aggregator.add("", stat(TODAY, 3, 1, 1, "99.999"));

        List<RideTrendPoint> trend = service.trend(3, true, null);

        assertThat(trend).extracting(RideTrendPoint::day)
                .containsExactly(TODAY.minusDays(2).toString(), TODAY.minusDays(1).toString(), TODAY.toString());
        assertThat(trend.get(0)).isEqualTo(new RideTrendPoint(TODAY.minusDays(2).toString(), 5, 4, 1, new Money("INR", new BigDecimal("400.00"))));
        assertThat(trend.get(1).requested()).isZero();
        assertThat(trend.get(2).revenue().value()).isEqualByComparingTo("100.00");
        assertThat(aggregator.lastFrom).as("only today is counted from the rides").isEqualTo(TODAY);
    }

    @Test
    void whenStoredDaysAreIncompleteTheWholePeriodIsCountedFromTheRides() {
        store.rows.put("|" + TODAY.minusDays(1), stat(TODAY.minusDays(1), 99, 99, 0, "1"));
        aggregator.add("", stat(TODAY.minusDays(2), 7, 6, 1, "70"));
        aggregator.add("", stat(TODAY, 1, 0, 0, "0"));

        List<RideTrendPoint> trend = service.trend(3, true, null);

        assertThat(aggregator.lastFrom).isEqualTo(TODAY.minusDays(2));
        assertThat(trend).extracting(RideTrendPoint::requested).containsExactly(7L, 0L, 1L);
    }

    @Test
    void anOrganizationsDayIsTheSumOfItsOwnAndTheUnownedRidesInTheLiveCount() {
        aggregator.add("", stat(TODAY, 1, 1, 0, "10"));
        aggregator.add("org-a", stat(TODAY, 2, 1, 1, "20"));

        List<RideTrendPoint> trend = service.trend(1, false, "org-a");

        assertThat(trend).hasSize(1);
        assertThat(trend.get(0).requested()).isEqualTo(3);
        assertThat(trend.get(0).revenue().value()).isEqualByComparingTo("30");
    }

    @Test
    void organizationAStoredAndLiveNumbersAreInvisibleToOrganizationB() {
        store.rows.put("org-a|" + TODAY.minusDays(1), stat(TODAY.minusDays(1), 50, 40, 10, "5000"));
        store.rows.put("org-b|" + TODAY.minusDays(1), stat(TODAY.minusDays(1), 2, 2, 0, "200"));
        aggregator.add("org-a", stat(TODAY, 30, 20, 10, "3000"));
        aggregator.add("org-b", stat(TODAY, 1, 1, 0, "100"));

        List<RideTrendPoint> asB = service.trend(2, false, "org-b");
        List<RideTrendPoint> asA = service.trend(2, false, "org-a");
        List<RideTrendPoint> all = service.trend(2, true, null);

        assertThat(asB).extracting(RideTrendPoint::requested).containsExactly(2L, 1L);
        assertThat(asB).extracting(p -> p.revenue().value().intValue()).containsExactly(200, 100);
        assertThat(asA).extracting(RideTrendPoint::requested).containsExactly(50L, 30L);
        assertThat(all).extracting(RideTrendPoint::requested).containsExactly(52L, 31L);
    }

    @Test
    void aCallerWithoutAnOrganizationSeesOnlyUnownedRides() {
        store.rows.put("|" + TODAY.minusDays(1), stat(TODAY.minusDays(1), 1, 1, 0, "10"));
        store.rows.put("org-a|" + TODAY.minusDays(1), stat(TODAY.minusDays(1), 8, 8, 0, "80"));
        aggregator.add("org-a", stat(TODAY, 9, 9, 0, "90"));

        assertThat(service.trend(2, false, null)).extracting(RideTrendPoint::requested).containsExactly(1L, 0L);
    }

    @Test
    void theNumberOfDaysDefaultsToThirtyAndIsClampedToTheWindow() {
        assertThat(service.trend(null, true, null)).hasSize(30);
        assertThat(service.trend(0, true, null)).hasSize(1);
        assertThat(service.trend(-5, true, null)).hasSize(1);
        assertThat(service.trend(1000, true, null)).hasSize(90);
    }

    @Test
    void aSingleDayTrendDoesNotTouchTheStore() {
        store.failOnRead = true;
        assertThat(service.trend(1, true, null)).hasSize(1);
    }

    @Test
    void aNullRevenueIsReadAsZero() {
        aggregator.add("", new DailyRideStat(TODAY, 1, 0, 0, null));
        assertThat(service.trend(1, true, null).get(0).revenue().value()).isEqualByComparingTo("0.00");
        assertThat(service.rebuild(TODAY, TODAY)).isEqualTo(1);
    }

    /** Applies the same organization rule as the SQL: own rows plus unowned rows, or everything when unrestricted. */
    private static boolean visible(String key, boolean unrestricted, String tenantId) {
        return unrestricted || key.isEmpty() || key.equals(tenantId);
    }

    private static final class FakeAggregator implements RideDayAggregator {
        private final Map<String, List<DailyRideStat>> rides = new LinkedHashMap<>();
        LocalDate lastFrom;
        LocalDate lastTo;

        void add(String tenant, DailyRideStat stat) {
            rides.computeIfAbsent(tenant, k -> new ArrayList<>()).add(stat);
        }

        @Override
        public Map<String, List<DailyRideStat>> aggregate(LocalDate from, LocalDate to, boolean unrestricted, String tenantId) {
            lastFrom = from;
            lastTo = to;
            Map<String, List<DailyRideStat>> out = new LinkedHashMap<>();
            rides.forEach((tenant, stats) -> {
                if (!visible(tenant, unrestricted, tenantId)) {
                    return;
                }
                List<DailyRideStat> inRange = stats.stream().filter(s -> !s.day().isBefore(from) && !s.day().isAfter(to)).toList();
                if (!inRange.isEmpty()) {
                    out.put(tenant, inRange);
                }
            });
            return out;
        }
    }

    private static final class FakeStore implements RideDailyStatsStore {
        final Map<String, DailyRideStat> rows = new TreeMap<>();
        boolean failOnRead;

        @Override
        public List<DailyRideStat> read(boolean unrestricted, String tenantId, LocalDate from, LocalDate to) {
            if (failOnRead) {
                throw new IllegalStateException("store must not be read");
            }
            Map<LocalDate, DailyRideStat> byDay = new TreeMap<>();
            rows.forEach((key, stat) -> {
                String tenant = key.substring(0, key.indexOf('|'));
                if (visible(tenant, unrestricted, tenantId) && !stat.day().isBefore(from) && !stat.day().isAfter(to)) {
                    byDay.merge(stat.day(), stat, (a, b) -> new DailyRideStat(a.day(), a.requested() + b.requested(),
                            a.completed() + b.completed(), a.cancelled() + b.cancelled(), a.revenue().add(b.revenue())));
                }
            });
            return new ArrayList<>(byDay.values());
        }

        @Override
        public void upsert(String tenantKey, DailyRideStat stat) {
            rows.put(tenantKey + "|" + stat.day(), stat);
        }

        @Override
        public Set<String> tenantKeys(LocalDate from, LocalDate to) {
            Set<String> keys = new LinkedHashSet<>();
            rows.forEach((key, stat) -> {
                if (!stat.day().isBefore(from) && !stat.day().isAfter(to)) {
                    keys.add(key.substring(0, key.indexOf('|')));
                }
            });
            return keys;
        }

        @Override
        public Optional<LocalDate> oldestDay() {
            return rows.values().stream().map(DailyRideStat::day).min(LocalDate::compareTo);
        }
    }
}
