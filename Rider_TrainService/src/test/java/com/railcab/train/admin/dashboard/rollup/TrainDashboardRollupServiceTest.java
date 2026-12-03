package com.railcab.train.admin.dashboard.rollup;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TrainDashboardRollupServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 5);

    /** What the bookings say, per organization, replaced by a test. */
    private final Map<String, List<DailyBookingStat>> bookings = new HashMap<>();
    private final FakeStore store = new FakeStore();
    private TrainDashboardRollupService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-05T10:00:00Z"), ZoneOffset.UTC);
        service = new TrainDashboardRollupService((from, to) -> {
            Map<String, List<DailyBookingStat>> inRange = new HashMap<>();
            bookings.forEach((tenant, days) -> inRange.put(tenant, days.stream().filter(d -> !d.day().isBefore(from) && !d.day().isAfter(to)).toList()));
            inRange.values().removeIf(List::isEmpty);
            return inRange;
        }, store, clock, "UTC");
    }

    private static DailyBookingStat stat(LocalDate day, long count, String revenue) {
        return new DailyBookingStat(day, count, new BigDecimal(revenue));
    }

    @Test
    void todayIsReadInTheServicesZone() {
        assertThat(service.today()).isEqualTo(TODAY);
    }

    @Test
    void aRebuildWritesEveryDayOfTheRangeForEveryOrganizationWithBookingsAndZeroForTheDaysWithNone() {
        bookings.put("org-a", List.of(stat(TODAY, 3, "300.5"), stat(TODAY.minusDays(2), 1, "10")));
        bookings.put("org-b", List.of(stat(TODAY.minusDays(1), 2, "50")));

        int written = service.rebuild(TODAY.minusDays(2), TODAY);

        assertThat(written).isEqualTo(6);
        assertThat(store.get("org-a", TODAY)).isEqualTo(stat(TODAY, 3, "300.50"));
        assertThat(store.get("org-a", TODAY.minusDays(1)).bookings()).isZero();
        assertThat(store.get("org-b", TODAY.minusDays(1))).isEqualTo(stat(TODAY.minusDays(1), 2, "50.00"));
        assertThat(store.get("org-b", TODAY).bookings()).isZero();
    }

    @Test
    void runningItAgainGivesTheSameNumbersNotDoubledOnes() {
        bookings.put("org-a", List.of(stat(TODAY, 3, "300")));

        service.rebuild(TODAY, TODAY);
        service.rebuild(TODAY, TODAY);

        assertThat(store.get("org-a", TODAY).bookings()).isEqualTo(3);
    }

    @Test
    void aDayThatLostAllItsBookingsIsSetBackToZero() {
        bookings.put("org-a", List.of(stat(TODAY, 3, "300")));
        service.rebuild(TODAY, TODAY);

        bookings.clear();
        service.rebuild(TODAY, TODAY);

        assertThat(store.get("org-a", TODAY).bookings()).isZero();
        assertThat(store.get("org-a", TODAY).revenue()).isEqualByComparingTo("0");
    }

    @Test
    void bookingsOfNoOrganizationAreKeptUnderTheSharedKey() {
        bookings.put(RollupConstants.SHARED_TENANT, List.of(stat(TODAY, 1, "5")));

        service.rebuild(TODAY, TODAY);

        assertThat(store.get(RollupConstants.SHARED_TENANT, TODAY).bookings()).isEqualTo(1);
    }

    @Test
    void theRegularRunRecomputesOnlyTheLatestDaysAndTheNightlyRunTheWholeWindow() {
        bookings.put("org-a", List.of(stat(TODAY, 1, "1")));

        service.rebuildRecent();
        assertThat(store.days("org-a")).hasSize(RollupConstants.RECENT_DAYS);

        service.rebuildAll();
        assertThat(store.days("org-a")).hasSize(RollupConstants.ROLLUP_DAYS);
        assertThat(store.days("org-a").first()).isEqualTo(TODAY.minusDays(RollupConstants.ROLLUP_DAYS - 1L));
    }

    @Test
    void backfillFillsAnEmptyTableOnceAndThenLeavesItAlone() {
        bookings.put("org-a", List.of(stat(TODAY, 1, "1")));

        assertThat(service.backfillIfNeeded()).isTrue();
        assertThat(store.oldestDay()).contains(TODAY.minusDays(RollupConstants.ROLLUP_DAYS - 1L));

        assertThat(service.backfillIfNeeded()).isFalse();
    }

    @Test
    void backfillRunsAgainWhenTheTableHoldsFewerDaysThanTheLongestChartAsksFor() {
        bookings.put("org-a", List.of(stat(TODAY, 1, "1")));
        service.rebuildRecent();

        assertThat(service.backfillIfNeeded()).isTrue();
    }

    /** An in-memory stand-in for the table. */
    private static final class FakeStore implements TrainDailyStatsStore {
        private final Map<String, TreeMap<LocalDate, DailyBookingStat>> rows = new HashMap<>();

        DailyBookingStat get(String tenant, LocalDate day) {
            return rows.get(tenant).get(day);
        }

        java.util.NavigableSet<LocalDate> days(String tenant) {
            return rows.get(tenant).navigableKeySet();
        }

        @Override
        public List<DailyBookingStat> read(String tenantId, boolean unrestricted, LocalDate from, LocalDate to) {
            return new ArrayList<>();
        }

        @Override
        public void upsert(String tenantKey, DailyBookingStat stat) {
            rows.computeIfAbsent(tenantKey, key -> new TreeMap<>()).put(stat.day(), stat);
        }

        @Override
        public Set<String> tenantKeys(LocalDate from, LocalDate to) {
            Set<String> keys = new LinkedHashSet<>();
            rows.forEach((tenant, days) -> {
                if (days.subMap(from, true, to, true).size() > 0) {
                    keys.add(tenant);
                }
            });
            return keys;
        }

        @Override
        public Optional<LocalDate> oldestDay() {
            return rows.values().stream().filter(days -> !days.isEmpty()).map(TreeMap::firstKey).min(LocalDate::compareTo);
        }
    }
}
