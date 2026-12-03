package com.railcab.train.admin.dashboard;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.admin.UserDirectory;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.admin.booking.AdminBookingMapper;
import com.railcab.train.admin.dashboard.dto.TrainDashboardChartResponse;
import com.railcab.train.admin.dashboard.dto.TrainDashboardSummaryResponse;
import com.railcab.train.admin.dashboard.rollup.DailyBookingStat;
import com.railcab.train.admin.dashboard.rollup.TrainDailyStatsStore;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingAdminFilter;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.booking.repository.TrainBookingStatusCountRow;
import com.railcab.train.booking.repository.TrainBookingTrendRow;
import com.railcab.train.booking.repository.TrainDashboardTodayStats;
import com.railcab.train.booking.repository.TrainDashboardYesterdayStats;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminDashboardServiceTest {

    private static final String ZONE = "UTC";
    private TrainBookingRepository repo;
    private UserDirectory users;
    private AdminDashboardService service;

    @BeforeEach
    void setUp() {
        repo = mock(TrainBookingRepository.class);
        users = mock(UserDirectory.class);
        service = new AdminDashboardService(repo, new AdminBookingMapper(new ObjectMapper()), users, ZONE);
        when(repo.findTodayStats(any())).thenReturn(new TrainDashboardTodayStats(0, null, 0, 0, 0));
        when(repo.findYesterdayStats(any(), any())).thenReturn(new TrainDashboardYesterdayStats(0, null, 0));
        when(repo.findTdrPending(anyInt())).thenReturn(List.of());
        when(repo.countByIrctcBookingStatus()).thenReturn(List.of());
        when(repo.findAllForAdmin(any(TrainBookingAdminFilter.class), anyInt())).thenReturn(List.of());
    }

    @Test
    void summaryWithNoDataHasZeroedMetricsAndFourStatusSlices() {
        TrainDashboardSummaryResponse r = service.summary();
        assertThat(r.metrics().bookingsToday()).isZero();
        assertThat(r.metrics().bookingsTodayDelta()).isZero();
        assertThat(r.metrics().revenueToday().value()).isEqualByComparingTo("0.00");
        assertThat(r.metrics().successRate()).isZero();
        assertThat(r.statusDistribution()).hasSize(4);
        assertThat(r.recentActivity()).isEmpty();
        verify(users, never()).findAll(anyCollection());
    }

    @Test
    void summaryComputesDeltasAndMergesStatuses() {
        when(repo.findTodayStats(any())).thenReturn(new TrainDashboardTodayStats(10, new BigDecimal("300"), 8, 1, 1));
        when(repo.findYesterdayStats(any(), any())).thenReturn(new TrainDashboardYesterdayStats(5, new BigDecimal("200"), 2));
        when(repo.countDistinctUsersSince(any())).thenReturn(6L);
        when(repo.countDistinctUsersBetween(any(), any())).thenReturn(3L);
        when(repo.countByLocalPaymentStatusUpdatedSince(anyString(), any())).thenReturn(4L);
        when(repo.findTdrPending(anyInt())).thenReturn(List.of(new TrainBooking(), new TrainBooking()));
        when(repo.countByIrctcBookingStatus()).thenReturn(List.of(
                new TrainBookingStatusCountRow("CNF", 7), new TrainBookingStatusCountRow("CNF", 2)));

        TrainDashboardSummaryResponse r = service.summary();

        assertThat(r.metrics().bookingsTodayDelta()).isEqualTo(100.0);
        assertThat(r.metrics().revenueTodayDelta()).isEqualTo(50.0);
        assertThat(r.metrics().activeUsers()).isEqualTo(6);
        assertThat(r.metrics().activeUsersDelta()).isEqualTo(100.0);
        assertThat(r.metrics().successRate()).isEqualTo(80.0);
        assertThat(r.metrics().successRateDelta()).isEqualTo(100.0);
        assertThat(r.metrics().refundsToday()).isEqualTo(4);
        assertThat(r.metrics().pendingTdrs()).isEqualTo(2);
        assertThat(r.statusDistribution().stream().mapToLong(TrainDashboardSummaryResponse.StatusDistributionItem::value).sum())
                .isEqualTo(9);
    }

    @Test
    void summaryRecentActivityResolvesOwnersAndFallbacks() {
        TrainBooking withOwner = new TrainBooking();
        withOwner.setId(1L);
        withOwner.setUserId("u1");
        withOwner.setPnr("PNR");
        withOwner.setIrctcBookingStatus("CNF");
        withOwner.setJourneyDate(LocalDate.of(2030, 1, 1));
        withOwner.setRazorpayPaymentId("pay_1");
        withOwner.setPassengers("[]");
        TrainBooking orphan = new TrainBooking();
        orphan.setId(2L);
        orphan.setContactMobile("9999999999");
        orphan.setTransactionId("txn");
        orphan.setRazorpayPaymentId(" ");
        orphan.setIrctcBookingStatus("FAILED");
        TrainBooking ownerNoName = new TrainBooking();
        ownerNoName.setId(3L);
        ownerNoName.setUserId("u2");
        when(repo.findAllForAdmin(any(TrainBookingAdminFilter.class), anyInt())).thenReturn(List.of(withOwner, orphan, ownerNoName));
        when(users.findAll(anyCollection())).thenReturn(Map.of(
                "u1", new UserSummary("u1", "Asha", "8888888888", null), "u2", new UserSummary("u2", null, null, null)));

        List<TrainDashboardSummaryResponse.RecentActivityItem> items = service.summary().recentActivity();

        assertThat(items).hasSize(3);
        verify(users).findAll(List.of("u1", "u2"));
        assertThat(items.get(0).pnr()).isEqualTo("PNR");
        assertThat(items.get(0).userName()).isEqualTo("Asha");
        assertThat(items.get(0).userPhone()).isEqualTo("8888888888");
        assertThat(items.get(0).transactionId()).isEqualTo("pay_1");
        assertThat(items.get(1).pnr()).isEqualTo("—");
        assertThat(items.get(1).userName()).isEmpty();
        assertThat(items.get(1).userPhone()).isEqualTo("9999999999");
        assertThat(items.get(1).transactionId()).isEqualTo("txn");
        assertThat(items.get(2).userPhone()).isEmpty();
    }

    @Test
    void chartBuildsOnePointPerDayForEachPeriod() {
        assertThat(service.chart(null).bookingTrend()).hasSize(7);
        assertThat(service.chart("30d").bookingTrend()).hasSize(30);
        assertThat(service.chart("90d").bookingTrend()).hasSize(90);
        assertThat(service.chart("bogus").bookingTrend()).hasSize(7);
        assertThat(service.chart("30d").bookingTrend().get(0).revenue().value()).isEqualByComparingTo("0.00");
    }

    @Test
    void chartAggregatesBookingsAndRevenuePerDay() {
        OffsetDateTime today = LocalDate.now(ZoneId.of(ZONE)).atTime(12, 0).atZone(ZoneId.of(ZONE)).toOffsetDateTime();
        when(repo.findTrendSince(any())).thenReturn(List.of(
                new TrainBookingTrendRow(today, new BigDecimal("10")), new TrainBookingTrendRow(today, null),
                new TrainBookingTrendRow(today, new BigDecimal("5.5"))));
        TrainDashboardChartResponse r = service.chart("7d");
        TrainDashboardChartResponse.BookingTrendPoint last = r.bookingTrend().get(6);
        assertThat(last.bookings()).isEqualTo(3);
        assertThat(last.revenue().value()).isEqualByComparingTo("15.50");
        assertThat(r.bookingTrend().get(0).bookings()).isZero();
    }

    private static TrainDailyStatsStore storeWith(List<DailyBookingStat> stored) {
        TrainDailyStatsStore store = mock(TrainDailyStatsStore.class);
        when(store.read(any(), org.mockito.ArgumentMatchers.anyBoolean(), any(), any())).thenReturn(stored);
        return store;
    }

    private static List<DailyBookingStat> daysBeforeToday(int count, long bookings) {
        LocalDate today = LocalDate.now(ZoneId.of(ZONE));
        List<DailyBookingStat> days = new java.util.ArrayList<>();
        for (int i = count; i >= 1; i--) {
            days.add(new DailyBookingStat(today.minusDays(i), bookings, new BigDecimal("100.00")));
        }
        return days;
    }

    @Test
    void chartReadsThePastDaysFromTheStoredNumbersAndOnlyTodayFromTheBookings() {
        TrainDailyStatsStore store = storeWith(daysBeforeToday(6, 4));
        AdminDashboardService stored = new AdminDashboardService(repo, new AdminBookingMapper(new ObjectMapper()), users, ZONE, store);
        OffsetDateTime todayStart = LocalDate.now(ZoneId.of(ZONE)).atStartOfDay(ZoneId.of(ZONE)).toOffsetDateTime();
        when(repo.findTrendSince(any())).thenReturn(List.of(new TrainBookingTrendRow(todayStart.plusHours(1), new BigDecimal("40"))));

        List<TrainDashboardChartResponse.BookingTrendPoint> trend = stored.chart("7d").bookingTrend();

        assertThat(trend).hasSize(7);
        assertThat(trend.subList(0, 6)).allSatisfy(point -> assertThat(point.bookings()).isEqualTo(4));
        assertThat(trend.get(6).bookings()).isEqualTo(1);
        assertThat(trend.get(6).revenue().value()).isEqualByComparingTo("40.00");
        verify(repo).findTrendSince(todayStart);
    }

    @Test
    void chartCountsFromTheBookingsWhenTheStoreCannotAnswerEveryPastDay() {
        TrainDailyStatsStore store = storeWith(daysBeforeToday(3, 4));
        AdminDashboardService stored = new AdminDashboardService(repo, new AdminBookingMapper(new ObjectMapper()), users, ZONE, store);
        when(repo.findTrendSince(any())).thenReturn(List.of());

        assertThat(stored.chart("7d").bookingTrend()).hasSize(7).allSatisfy(point -> assertThat(point.bookings()).isZero());
        LocalDate start = LocalDate.now(ZoneId.of(ZONE)).minusDays(6);
        verify(repo).findTrendSince(start.atStartOfDay(ZoneId.of(ZONE)).toOffsetDateTime());
    }

    @Test
    void chartCountsFromTheBookingsWhenTheStoreFails() {
        TrainDailyStatsStore store = mock(TrainDailyStatsStore.class);
        when(store.read(any(), org.mockito.ArgumentMatchers.anyBoolean(), any(), any())).thenThrow(new IllegalStateException("down"));
        AdminDashboardService stored = new AdminDashboardService(repo, new AdminBookingMapper(new ObjectMapper()), users, ZONE, store);
        when(repo.findTrendSince(any())).thenReturn(List.of());

        assertThat(stored.chart("30d").bookingTrend()).hasSize(30);
    }
}
