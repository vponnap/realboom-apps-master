package com.matrimonial.api.service.ops;

import com.matrimonial.api.config.AnalyticsRollupProperties;
import com.matrimonial.api.domain.AnalyticsMetric;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.PaymentTransaction;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.dto.AnalyticsTimeSeriesResponse;
import com.matrimonial.api.repository.AnalyticsDailyStatsRepository;
import com.matrimonial.api.repository.AuditLogRepository;
import com.matrimonial.api.repository.InterestRepository;
import com.matrimonial.api.repository.MessageRepository;
import com.matrimonial.api.repository.MutualMatchRepository;
import com.matrimonial.api.repository.PaymentTransactionRepository;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.RefundRepository;
import com.matrimonial.api.repository.ReportRepository;
import com.matrimonial.api.repository.SubscriptionRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Eligibility of the daily rollup fast path of the time-series, and that it gives what the live path gives. */
class AnalyticsRollupReaderTest {

    /** "Now": Thursday 2026-11-05 12:00 UTC, so today is the 5th and the 2nd is a Monday. */
    private static final Instant NOW = Instant.parse("2026-11-05T12:00:00Z");
    private static final Instant MON = Instant.parse("2026-11-02T00:00:00Z");
    private static final Instant THURSDAY = Instant.parse("2026-11-05T00:00:00Z");
    private static final Instant TOMORROW = Instant.parse("2026-11-06T00:00:00Z");

    private final UserRepository users = mock(UserRepository.class);
    private final ProfileRepository profiles = mock(ProfileRepository.class);
    private final MessageRepository messages = mock(MessageRepository.class);
    private final PaymentTransactionRepository payments = mock(PaymentTransactionRepository.class);
    private final OrganizationVisibility visibility = mock(OrganizationVisibility.class);
    private final FakeAnalyticsDailyStatsRepository store = new FakeAnalyticsDailyStatsRepository();
    private final AnalyticsRollupProperties properties = new AnalyticsRollupProperties();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private AnalyticsRangeService rollupService;
    private AnalyticsRangeService liveService;

    @BeforeEach
    void setUp() {
        InterestRepository interests = mock(InterestRepository.class);
        MutualMatchRepository matches = mock(MutualMatchRepository.class);
        RefundRepository refunds = mock(RefundRepository.class);
        ReportRepository reports = mock(ReportRepository.class);
        SubscriptionRepository subscriptions = mock(SubscriptionRepository.class);
        AuditLogRepository audit = mock(AuditLogRepository.class);
        when(users.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(profiles.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(interests.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(matches.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(reports.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(audit.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(refunds.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(payments.findCreatedBetween(any(), any())).thenReturn(List.of());
        when(messages.countSentBetween(any(), any())).thenReturn(0L);
        when(visibility.restrictedTenant()).thenReturn(Optional.empty());
        when(visibility.callerFranchises()).thenReturn(List.of());
        AnalyticsRollupReader reader = new AnalyticsRollupReader(store, properties, clock);
        rollupService = new AnalyticsRangeService(users, profiles, interests, matches, messages, payments, refunds, reports,
                subscriptions, audit, visibility, clock, reader);
        liveService = new AnalyticsRangeService(users, profiles, interests, matches, messages, payments, refunds, reports,
                subscriptions, audit, visibility, clock);
    }

    private static User user(String id, Instant at) {
        return User.builder().id(id).createdAt(at).build();
    }

    private static PaymentTransaction payment(String id, Instant at, DomainEnums.PaymentStatus status, String amount) {
        return PaymentTransaction.builder().id(id).profileId("p").status(status).amount(new BigDecimal(amount)).createdAt(at).build();
    }

    private void storeDay(String day, Map<AnalyticsMetric, String> metrics) {
        Map<AnalyticsMetric, BigDecimal> values = new EnumMap<>(AnalyticsMetric.class);
        metrics.forEach((m, v) -> values.put(m, new BigDecimal(v)));
        store.putDay(LocalDate.parse(day), values);
    }

    /** Marks the days 2026-11-02 to 2026-11-04 as computed, with a known set of numbers. */
    private void storeThreeDays() {
        storeDay("2026-11-02", Map.of(AnalyticsMetric.SIGNUPS, "2", AnalyticsMetric.REVENUE_GROSS, "100.00"));
        storeDay("2026-11-03", Map.of());
        storeDay("2026-11-04", Map.of(AnalyticsMetric.SIGNUPS, "1", AnalyticsMetric.MESSAGES_SENT, "7"));
    }

    private static AnalyticsTimeSeriesResponse.Series series(AnalyticsTimeSeriesResponse r, String key) {
        return r.getSeries().stream().filter(s -> s.getKey().equals(key)).findFirst().orElseThrow();
    }

    private static List<Double> doubles(AnalyticsTimeSeriesResponse.Series s) {
        return s.numbers().stream().map(BigDecimal::doubleValue).toList();
    }

    @Test
    void alignedRangeWithAllPastDaysStoredIsServedFromTheRollupAndTodayIsAddedLive() {
        storeThreeDays();
        when(users.findCreatedBetween(any(), any())).thenReturn(List.of(user("today", NOW.minusSeconds(3600))));
        when(payments.findCreatedBetween(any(), any()))
                .thenReturn(List.of(payment("t", NOW.minusSeconds(60), DomainEnums.PaymentStatus.SUCCEEDED, "50.00")));
        when(messages.countSentBetween(any(), any())).thenReturn(4L);

        AnalyticsTimeSeriesResponse response = rollupService.timeSeries(MON, TOMORROW, "DAY");

        assertThat(response.getBuckets()).hasSize(4);
        assertThat(doubles(series(response, "signups"))).containsExactly(2d, 0d, 1d, 1d);
        assertThat(doubles(series(response, "revenueGross"))).containsExactly(100d, 0d, 0d, 50d);
        assertThat(doubles(series(response, "messagesSent"))).containsExactly(0d, 0d, 7d, 4d);
        assertThat(series(response, "revenueGross").getUnit()).isEqualTo("MONEY");
        assertThat(series(response, "signups").getUnit()).isEqualTo("COUNT");
        // The past days were never loaded from the source tables; only today's window was.
        verify(users).findCreatedBetween(THURSDAY, TOMORROW);
        verify(users, never()).findCreatedBetween(MON, TOMORROW);
    }

    @Test
    void rangeEndingBeforeTodayNeedsNoLiveQuery() {
        storeThreeDays();

        AnalyticsTimeSeriesResponse response = rollupService.timeSeries(MON, THURSDAY, "DAY");

        assertThat(doubles(series(response, "signups"))).containsExactly(2d, 0d, 1d);
        verify(users, never()).findCreatedBetween(any(), any());
        verify(messages, never()).countSentBetween(any(), any());
    }

    @Test
    void nonAlignedRangeIsComputedLive() {
        storeThreeDays();

        rollupService.timeSeries(MON.plusSeconds(60), TOMORROW, "DAY");

        assertThat(store.scopesRead).isEmpty();
        verify(users).findCreatedBetween(MON.plusSeconds(60), TOMORROW);
    }

    @Test
    void toNowIsNotAlignedSoItIsLive() {
        storeThreeDays();

        rollupService.timeSeries(MON, NOW, "DAY");

        assertThat(store.scopesRead).isEmpty();
        verify(users).findCreatedBetween(MON, NOW);
    }

    @Test
    void aMissingDayMarkerFallsBackToLive() {
        storeThreeDays();
        store.markers.remove(LocalDate.parse("2026-11-03"));

        rollupService.timeSeries(MON, TOMORROW, "DAY");

        assertThat(store.scopesRead).isEmpty();
        verify(users).findCreatedBetween(MON, TOMORROW);
    }

    @Test
    void aComputedDayWithAllZerosIsServedAsZeros() {
        storeDay("2026-11-02", Map.of());
        storeDay("2026-11-03", Map.of());

        AnalyticsTimeSeriesResponse response = rollupService.timeSeries(MON, Instant.parse("2026-11-04T00:00:00Z"), "DAY");

        assertThat(doubles(series(response, "signups"))).containsExactly(0d, 0d);
        assertThat(store.scopesRead).hasSize(1);
    }

    @Test
    void rangeOfOnlyTodayIsLive() {
        rollupService.timeSeries(THURSDAY, TOMORROW, "DAY");

        assertThat(store.scopesRead).isEmpty();
    }

    @Test
    void disabledOrUnsupportedStoreIsLive() {
        storeThreeDays();
        properties.setEnabled(false);
        rollupService.timeSeries(MON, TOMORROW, "DAY");
        properties.setEnabled(true);
        store.supported = false;
        rollupService.timeSeries(MON, TOMORROW, "DAY");

        assertThat(store.scopesRead).isEmpty();
        verify(users, times(2)).findCreatedBetween(MON, TOMORROW);
    }

    @Test
    void aFailingStoreFallsBackToLive() {
        storeThreeDays();
        store.failReads = true;

        AnalyticsTimeSeriesResponse response = rollupService.timeSeries(MON, TOMORROW, "DAY");

        assertThat(response.getBuckets()).hasSize(4);
        verify(users).findCreatedBetween(MON, TOMORROW);
    }

    @Test
    void weekAndMonthBucketsAreSumsOfTheStoredDays() {
        storeThreeDays();

        AnalyticsTimeSeriesResponse week = rollupService.timeSeries(MON, THURSDAY, "WEEK");

        assertThat(week.getBuckets()).containsExactly(MON);
        assertThat(doubles(series(week, "signups"))).containsExactly(3d);
        assertThat(doubles(series(week, "revenueGross"))).containsExactly(100d);
        assertThat(doubles(series(week, "messagesSent"))).containsExactly(7d);
    }

    @Test
    void monthRangeStartingInsideItsFirstBucketIsLiveBecauseLiveMessageCountsStartAtTheBucketStart() {
        storeThreeDays();

        rollupService.timeSeries(MON, THURSDAY, "MONTH");

        assertThat(store.scopesRead).isEmpty();
        verify(users).findCreatedBetween(MON, THURSDAY);
    }

    @Test
    void monthRangeStartingOnTheFirstIsServedFromTheRollupAndEqualsLive() {
        storeDay("2026-11-01", Map.of(AnalyticsMetric.SIGNUPS, "4"));
        storeThreeDays();

        AnalyticsTimeSeriesResponse fast = rollupService.timeSeries(Instant.parse("2026-11-01T00:00:00Z"), THURSDAY, "MONTH");

        assertThat(store.scopesRead).hasSize(1);
        assertThat(doubles(series(fast, "signups"))).containsExactly(7d);
    }

    @Test
    void restrictedCallerSumsOnlyTheirTenantAndFranchises() {
        storeThreeDays();
        when(visibility.restrictedTenant()).thenReturn(Optional.of("org-a"));
        when(visibility.callerFranchises()).thenReturn(List.of("f2", "f1"));

        rollupService.timeSeries(MON, THURSDAY, "DAY");

        assertThat(store.scopesRead).hasSize(1);
        AnalyticsDailyStatsRepository.Scope scope = store.scopesRead.get(0);
        assertThat(scope.everyone()).isFalse();
        assertThat(scope.tenant()).isEqualTo("org-a");
        assertThat(scope.franchises()).containsExactlyInAnyOrder("f1", "f2");
    }

    @Test
    void unrestrictedCallerSumsEveryone() {
        storeThreeDays();

        rollupService.timeSeries(MON, THURSDAY, "DAY");

        assertThat(store.scopesRead).containsExactly(AnalyticsDailyStatsRepository.Scope.all());
    }

    /** The rollup answer equals the live answer: store each past day with what the live path computes for that day. */
    @Test
    void rollupResultEqualsLiveResultForTheSameData() {
        Instant d2 = MON.plusSeconds(3600);
        Instant d3 = MON.plus(1, ChronoUnit.DAYS).plusSeconds(10);
        Instant d4 = MON.plus(2, ChronoUnit.DAYS).plusSeconds(99);
        Instant today = NOW.minusSeconds(10);
        List<User> allUsers = List.of(user("a", d2), user("b", d2.plusSeconds(5)), user("c", d4), user("d", today));
        List<PaymentTransaction> allPayments = List.of(
                payment("1", d2, DomainEnums.PaymentStatus.SUCCEEDED, "10.50"),
                payment("2", d3, DomainEnums.PaymentStatus.FAILED, "5.00"),
                payment("3", d4, DomainEnums.PaymentStatus.SUCCEEDED, "20.25"),
                payment("4", today, DomainEnums.PaymentStatus.SUCCEEDED, "1.25"));
        when(users.findCreatedBetween(any(), any()))
                .thenAnswer(inv -> inRange(allUsers, inv.getArgument(0), inv.getArgument(1), User::getCreatedAt));
        when(payments.findCreatedBetween(any(), any()))
                .thenAnswer(inv -> inRange(allPayments, inv.getArgument(0), inv.getArgument(1), PaymentTransaction::getCreatedAt));
        // Three messages are sent per whole or partial UTC day in the window, like a real table would count.
        when(messages.countSentBetween(any(), any())).thenAnswer(inv -> {
            Instant from = inv.getArgument(0);
            Instant to = inv.getArgument(1);
            long days = 0;
            for (Instant d = from.truncatedTo(ChronoUnit.DAYS); d.isBefore(to); d = d.plus(1, ChronoUnit.DAYS)) {
                days++;
            }
            return 3L * days;
        });

        for (int i = 0; i < 3; i++) {
            Instant start = MON.plus(i, ChronoUnit.DAYS);
            AnalyticsTimeSeriesResponse day = liveService.timeSeries(start, start.plus(1, ChronoUnit.DAYS), "DAY");
            Map<AnalyticsMetric, BigDecimal> values = new EnumMap<>(AnalyticsMetric.class);
            for (AnalyticsMetric metric : AnalyticsMetric.ALL) {
                values.put(metric, series(day, metric.key()).numbers().get(0));
            }
            store.putDay(LocalDate.parse("2026-11-0" + (2 + i)), values);
        }

        for (String interval : List.of("DAY", "WEEK")) {
            AnalyticsTimeSeriesResponse fast = rollupService.timeSeries(MON, TOMORROW, interval);
            AnalyticsTimeSeriesResponse live = liveService.timeSeries(MON, TOMORROW, interval);
            assertThat(fast.getBuckets()).isEqualTo(live.getBuckets());
            assertThat(fast.getSeries()).hasSameSizeAs(live.getSeries());
            for (int i = 0; i < live.getSeries().size(); i++) {
                AnalyticsTimeSeriesResponse.Series expected = live.getSeries().get(i);
                AnalyticsTimeSeriesResponse.Series actual = fast.getSeries().get(i);
                assertThat(actual.getKey()).isEqualTo(expected.getKey());
                assertThat(actual.getUnit()).isEqualTo(expected.getUnit());
                assertThat(actual.numbers()).usingElementComparator(BigDecimal::compareTo).isEqualTo(expected.numbers());
            }
        }
    }

    private static <T> List<T> inRange(List<T> rows, Instant from, Instant to, Function<T, Instant> at) {
        return rows.stream().filter(r -> !at.apply(r).isBefore(from) && at.apply(r).isBefore(to)).toList();
    }
}
