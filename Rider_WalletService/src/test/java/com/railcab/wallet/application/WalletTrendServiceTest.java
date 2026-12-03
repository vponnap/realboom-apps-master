package com.railcab.wallet.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.railcab.wallet.application.view.WalletTrendView;
import com.railcab.wallet.domain.model.DailyJournalStat;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.JournalDayAggregator;
import com.railcab.wallet.domain.port.SchedulerLock;
import com.railcab.wallet.domain.port.WalletDailyStatsStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

class WalletTrendServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 5);
    private static final String ORG = "org-a";

    /** What the journals say, per organization, replaced by a test. */
    private final Map<String, List<DailyJournalStat>> journals = new HashMap<>();
    private final FakeStore store = new FakeStore();
    private final List<String> leaseCalls = new ArrayList<>();
    private boolean leaseFree = true;
    private int aggregateCalls;
    private LocalDate lastAggregateFrom;
    private WalletTrendService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-05T10:00:00Z"), ZoneOffset.UTC);
        JournalDayAggregator aggregator = (from, to, zone) -> {
            aggregateCalls++;
            lastAggregateFrom = from;
            Map<String, List<DailyJournalStat>> inRange = new HashMap<>();
            journals.forEach((tenant, stats) -> inRange.put(tenant,
                    stats.stream().filter(s -> !s.day().isBefore(from) && !s.day().isAfter(to)).toList()));
            inRange.values().removeIf(List::isEmpty);
            return inRange;
        };
        SchedulerLock lock = new SchedulerLock() {
            @Override
            public boolean tryAcquire(String name, long ttlMillis) {
                leaseCalls.add("take:" + name);
                return leaseFree;
            }

            @Override
            public void release(String name) {
                leaseCalls.add("release:" + name);
            }
        };
        WalletSettings settings = new WalletSettings(Money.of("1"), Money.of("1"), Money.of("1"), Duration.ofHours(1),
                Duration.ofHours(1), false, "default", 10, 10, 3, 10, Duration.ofSeconds(30));
        service = new WalletTrendService(aggregator, store, lock, settings, clock, "UTC");
    }

    private static DailyJournalStat stat(LocalDate day, String type, long count, String amount) {
        return new DailyJournalStat(day, type, count, new BigDecimal(amount));
    }

    @Test
    void todayIsReadInTheConfiguredZone() {
        assertThat(service.today()).isEqualTo(TODAY);
    }

    @Test
    void aRebuildStoresEachDaysTypesAndATotalsRowAndStoresZeroTotalsForQuietDays() {
        journals.put(ORG, List.of(stat(TODAY, "PURCHASE", 2, "300"), stat(TODAY, "CONSUME", 1, "50.5"), stat(TODAY.minusDays(2), "PURCHASE", 1, "10")));

        int written = service.rebuild(TODAY.minusDays(2), TODAY);

        assertThat(written).isEqualTo(3);
        List<DailyJournalStat> today = store.day(ORG, TODAY);
        assertThat(today).extracting(DailyJournalStat::journalType).containsExactlyInAnyOrder("PURCHASE", "CONSUME", "*");
        assertThat(today.stream().filter(DailyJournalStat::isTotal).findFirst().orElseThrow()).satisfies(total -> {
            assertThat(total.journals()).isEqualTo(3);
            assertThat(total.amount()).isEqualByComparingTo("350.50");
        });
        List<DailyJournalStat> quiet = store.day(ORG, TODAY.minusDays(1));
        assertThat(quiet).hasSize(1);
        assertThat(quiet.get(0).isTotal()).isTrue();
        assertThat(quiet.get(0).journals()).isZero();
    }

    @Test
    void runningARebuildAgainGivesTheSameNumbers() {
        journals.put(ORG, List.of(stat(TODAY, "PURCHASE", 2, "300")));

        service.rebuild(TODAY, TODAY);
        service.rebuild(TODAY, TODAY);

        assertThat(store.day(ORG, TODAY)).hasSize(2);
        assertThat(store.day(ORG, TODAY).stream().filter(s -> s.journalType().equals("PURCHASE")).findFirst().orElseThrow().journals()).isEqualTo(2);
    }

    @Test
    void aDayThatLostAllItsJournalsIsResetToZero() {
        journals.put(ORG, List.of(stat(TODAY, "PURCHASE", 2, "300")));
        service.rebuild(TODAY, TODAY);

        journals.clear();
        service.rebuild(TODAY, TODAY);

        assertThat(store.day(ORG, TODAY)).hasSize(1).allSatisfy(s -> assertThat(s.journals()).isZero());
    }

    @Test
    void theRegularRunRecomputesOnlyTheLatestDaysAndTheNightlyRunTheWholeWindow() {
        journals.put(ORG, List.of(stat(TODAY, "PURCHASE", 1, "1")));

        service.rebuildRecent();
        assertThat(store.dayCount(ORG)).isEqualTo(WalletTrendConstants.RECENT_DAYS);

        service.rebuildAll();
        assertThat(store.dayCount(ORG)).isEqualTo(WalletTrendConstants.MAX_DAYS);
    }

    @Test
    void backfillFillsAnEmptyOrShortTableOnceAndThenLeavesItAlone() {
        journals.put(ORG, List.of(stat(TODAY, "PURCHASE", 1, "1")));

        assertThat(service.backfillIfNeeded()).isTrue();
        assertThat(service.backfillIfNeeded()).isFalse();
    }

    @Test
    void scheduledRunsTakeTheLeaseAndReleaseItAndDoNothingWhenAnotherInstanceHoldsIt() {
        journals.put(ORG, List.of(stat(TODAY, "PURCHASE", 1, "1")));

        assertThat(service.runScheduledRecent()).isPositive();
        assertThat(leaseCalls).containsExactly("take:wallet-daily-stats", "release:wallet-daily-stats");

        leaseCalls.clear();
        leaseFree = false;
        assertThat(service.runScheduledRecent()).isZero();
        assertThat(leaseCalls).containsExactly("take:wallet-daily-stats");
    }

    @Test
    void theTrendReadsPastDaysFromTheStoreAndOnlyTodayFromTheJournals() {
        journals.put(ORG, List.of(stat(TODAY, "PURCHASE", 1, "40")));
        for (int i = 1; i <= 6; i++) {
            store.replaceDay(ORG, TODAY.minusDays(i), List.of(stat(TODAY.minusDays(i), "PURCHASE", 2, "100"), stat(TODAY.minusDays(i), "*", 2, "100")));
        }
        aggregateCalls = 0;

        WalletTrendView view = service.trend(ORG, 7);

        assertThat(view.days()).hasSize(7).startsWith(TODAY.minusDays(6)).endsWith(TODAY);
        assertThat(view.series()).hasSize(1);
        assertThat(view.series().get(0).journalType()).isEqualTo("PURCHASE");
        assertThat(view.series().get(0).amounts().get(0)).isEqualByComparingTo("100");
        assertThat(view.series().get(0).amounts().get(6)).isEqualByComparingTo("40");
        assertThat(view.series().get(0).counts().get(6)).isEqualTo(1);
        assertThat(aggregateCalls).isEqualTo(1);
        assertThat(lastAggregateFrom).isEqualTo(TODAY);
    }

    @Test
    void theTrendCountsTheWholePeriodFromTheJournalsWhenTheStoreCannotAnswerEveryPastDay() {
        journals.put(ORG, List.of(stat(TODAY.minusDays(3), "CONSUME", 5, "75")));
        store.replaceDay(ORG, TODAY.minusDays(1), List.of(stat(TODAY.minusDays(1), "*", 0, "0")));

        WalletTrendView view = service.trend(ORG, 7);

        assertThat(lastAggregateFrom).isEqualTo(TODAY.minusDays(6));
        assertThat(view.series()).extracting(WalletTrendView.Series::journalType).containsExactly("CONSUME");
        assertThat(view.series().get(0).amounts().get(3)).isEqualByComparingTo("75");
    }

    @Test
    void theTrendKeepsTheBusiestTypesByValueAndClampsTheNumberOfDays() {
        List<DailyJournalStat> many = new ArrayList<>();
        String[] types = {"A", "B", "C", "D", "E", "F"};
        for (int i = 0; i < types.length; i++) {
            many.add(stat(TODAY, types[i], 1, String.valueOf((i + 1) * 10)));
        }
        journals.put(ORG, many);

        WalletTrendView view = service.trend(ORG, 1000);

        assertThat(view.days()).hasSize(WalletTrendConstants.MAX_DAYS);
        assertThat(view.series()).extracting(WalletTrendView.Series::journalType).containsExactly("F", "E", "D", "C");
        assertThat(service.trend(ORG, 1).days()).hasSize(WalletTrendConstants.MIN_DAYS);
    }

    @Test
    void anotherOrganizationsJournalsAreNeverInTheTrend() {
        journals.put("org-b", List.of(stat(TODAY, "PURCHASE", 9, "999")));

        assertThat(service.trend(ORG, 7).series()).isEmpty();
    }

    /** An in-memory stand-in for the table. */
    private static final class FakeStore implements WalletDailyStatsStore {
        private final Map<String, TreeMap<LocalDate, List<DailyJournalStat>>> rows = new HashMap<>();

        List<DailyJournalStat> day(String tenant, LocalDate day) {
            return rows.getOrDefault(tenant, new TreeMap<>()).getOrDefault(day, List.of());
        }

        int dayCount(String tenant) {
            return rows.getOrDefault(tenant, new TreeMap<>()).size();
        }

        @Override
        public List<DailyJournalStat> read(String tenantId, LocalDate from, LocalDate to) {
            List<DailyJournalStat> out = new ArrayList<>();
            rows.getOrDefault(tenantId, new TreeMap<>()).subMap(from, true, to, true).values().forEach(out::addAll);
            return out;
        }

        @Override
        public void replaceDay(String tenantId, LocalDate day, List<DailyJournalStat> stats) {
            rows.computeIfAbsent(tenantId, key -> new TreeMap<>()).put(day, List.copyOf(stats));
        }

        @Override
        public Set<String> tenantIds(LocalDate from, LocalDate to) {
            Set<String> keys = new LinkedHashSet<>();
            rows.forEach((tenant, days) -> {
                if (!days.subMap(from, true, to, true).isEmpty()) {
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
