package com.railcab.train.admin.dashboard;

import com.railcab.train.common.money.Amounts;
import com.railcab.train.admin.OwnerLookup;
import com.railcab.train.admin.UserDirectory;
import com.railcab.train.admin.UserSummary;
import com.railcab.train.admin.booking.AdminBookingConstants;
import com.railcab.train.admin.booking.AdminBookingMapper;
import com.railcab.train.admin.dashboard.dto.TrainDashboardChartResponse;
import com.railcab.train.admin.dashboard.rollup.DailyBookingStat;
import com.railcab.train.admin.dashboard.rollup.TrainDailyStatsStore;
import com.railcab.train.security.TenantAccess;
import com.railcab.train.admin.dashboard.dto.TrainDashboardSummaryResponse;
import com.railcab.train.booking.persistence.TrainBooking;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.booking.repository.TrainBookingStatusCountRow;
import com.railcab.train.booking.repository.TrainBookingTrendRow;
import com.railcab.train.booking.repository.TrainBookingAdminFilter;
import com.railcab.train.booking.repository.TrainDashboardTodayStats;
import com.railcab.train.booking.repository.TrainDashboardYesterdayStats;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Implements {@link AdminDashboardUseCase} (port of Aditya's AdminTrainDashboardService). */
@Service
public class AdminDashboardService implements AdminDashboardUseCase {

    private final TrainBookingRepository bookings;
    private final AdminBookingMapper bookingMapper;
    private final UserDirectory users;
    private final ZoneId zone;
    /** The stored daily numbers; null when the rollup is not available (MongoDB mode, or switched off), and the chart reads the bookings. */
    private final TrainDailyStatsStore stats;

    /**
     * @param bookings      booking port
     * @param bookingMapper status and passenger mapping
     * @param users         user directory
     * @param zone          time zone that defines "today" (property {@code railcab.train.admin.zone})
     */
    @Autowired
    public AdminDashboardService(TrainBookingRepository bookings, AdminBookingMapper bookingMapper, UserDirectory users,
                                 @Value("${railcab.train.admin.zone:" + AdminDashboardConstants.DEFAULT_ZONE + "}") String zone,
                                 ObjectProvider<TrainDailyStatsStore> stats) {
        this(bookings, bookingMapper, users, zone, stats.getIfAvailable());
    }

    /** Without the stored daily numbers: the chart reads the bookings directly. */
    public AdminDashboardService(TrainBookingRepository bookings, AdminBookingMapper bookingMapper, UserDirectory users, String zone) {
        this(bookings, bookingMapper, users, zone, (TrainDailyStatsStore) null);
    }

    /** With a given store of daily numbers (or none). */
    public AdminDashboardService(TrainBookingRepository bookings, AdminBookingMapper bookingMapper, UserDirectory users, String zone,
                                 TrainDailyStatsStore stats) {
        this.bookings = bookings;
        this.bookingMapper = bookingMapper;
        this.users = users;
        this.zone = ZoneId.of(zone);
        this.stats = stats;
    }

    @Override
    public TrainDashboardSummaryResponse summary() {
        LocalDate today = LocalDate.now(zone);
        OffsetDateTime todayStart = today.atStartOfDay(zone).toOffsetDateTime();
        OffsetDateTime yesterdayStart = today.minusDays(1).atStartOfDay(zone).toOffsetDateTime();

        TrainDashboardTodayStats todayStats = bookings.findTodayStats(todayStart);
        TrainDashboardYesterdayStats yesterdayStats = bookings.findYesterdayStats(yesterdayStart, todayStart);
        long activeToday = bookings.countDistinctUsersSince(todayStart);
        long activeYesterday = bookings.countDistinctUsersBetween(yesterdayStart, todayStart);
        long refundsToday = bookings.countByLocalPaymentStatusUpdatedSince(
                AdminDashboardConstants.REFUNDED_PAYMENT_STATUS, todayStart);
        long pendingTdrs = bookings.findTdrPending(AdminDashboardConstants.PENDING_TDR_COUNT_CAP).size();

        long bookingsToday = todayStats.total();
        long bookingsYesterday = yesterdayStats.total();
        BigDecimal revenueToday = nz(todayStats.revenue());
        BigDecimal revenueYesterday = nz(yesterdayStats.revenue());
        double successRate = percent(todayStats.confirmed(), bookingsToday);
        double successRateYesterday = percent(yesterdayStats.confirmed(), bookingsYesterday);

        TrainDashboardSummaryResponse.Metrics metrics = new TrainDashboardSummaryResponse.Metrics(bookingsToday,
                delta(bookingsToday, bookingsYesterday), Amounts.of(revenueToday),
                delta(revenueToday.doubleValue(), revenueYesterday.doubleValue()), activeToday,
                delta(activeToday, activeYesterday), successRate, delta(successRate, successRateYesterday),
                todayStats.pending(), todayStats.failed(), refundsToday, pendingTdrs);

        Map<String, Long> distribution = new LinkedHashMap<>();
        distribution.put(AdminBookingConstants.LABEL_CONFIRMED, 0L);
        distribution.put(AdminBookingConstants.LABEL_PENDING, 0L);
        distribution.put(AdminBookingConstants.LABEL_FAILED, 0L);
        distribution.put(AdminBookingConstants.LABEL_CANCELLED, 0L);
        for (TrainBookingStatusCountRow row : bookings.countByIrctcBookingStatus()) {
            distribution.merge(bookingMapper.mapBookingStatus(row.irctcBookingStatus()), row.count(), Long::sum);
        }
        List<TrainDashboardSummaryResponse.StatusDistributionItem> statusDistribution = distribution.entrySet().stream()
                .map(e -> new TrainDashboardSummaryResponse.StatusDistributionItem(e.getKey(), e.getValue())).toList();

        List<TrainBooking> recent = bookings.findAllForAdmin(TrainBookingAdminFilter.none(),
                AdminDashboardConstants.RECENT_ACTIVITY_SIZE);
        List<String> ids = recent.stream().map(TrainBooking::getUserId).filter(java.util.Objects::nonNull).distinct().toList();
        Map<String, UserSummary> owners = ids.isEmpty() ? Map.of() : users.findAll(ids);
        List<TrainDashboardSummaryResponse.RecentActivityItem> recentActivity = recent.stream()
                .map(b -> toRecentActivity(b, OwnerLookup.of(owners, b.getUserId()))).toList();

        return new TrainDashboardSummaryResponse(metrics, statusDistribution, recentActivity);
    }

    @Override
    public TrainDashboardChartResponse chart(String period) {
        int periodDays = "90d".equals(period) ? 90 : "30d".equals(period) ? 30 : 7;
        LocalDate periodStartDate = LocalDate.now(zone).minusDays(periodDays - 1L);
        OffsetDateTime periodStart = periodStartDate.atStartOfDay(zone).toOffsetDateTime();

        Map<LocalDate, Long> bookingsByDay = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> revenueByDay = new LinkedHashMap<>();
        LocalDate today = LocalDate.now(zone);
        List<DailyBookingStat> stored = storedDays(periodStartDate, today.minusDays(1));
        // The past days come from the stored daily numbers (one indexed read) when they are all there; today, and any period the store
        // cannot fully answer, is counted from the bookings, which gives the same figures, only slower.
        boolean fromStore = stored != null && stored.size() >= periodDays - 1;
        if (fromStore) {
            stored.forEach(stat -> {
                bookingsByDay.put(stat.day(), stat.bookings());
                revenueByDay.put(stat.day(), nz(stat.revenue()));
            });
        }
        OffsetDateTime liveFrom = fromStore ? today.atStartOfDay(zone).toOffsetDateTime() : periodStart;
        for (TrainBookingTrendRow row : bookings.findTrendSince(liveFrom)) {
            LocalDate day = row.createdAt().atZoneSameInstant(zone).toLocalDate();
            bookingsByDay.merge(day, 1L, Long::sum);
            revenueByDay.merge(day, nz(row.totalAmount()), BigDecimal::add);
        }

        List<TrainDashboardChartResponse.BookingTrendPoint> trend = new ArrayList<>();
        for (int i = 0; i < periodDays; i++) {
            LocalDate day = periodStartDate.plusDays(i);
            String label = periodDays == 7 ? day.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
                    : day.getDayOfMonth() + "/" + day.getMonthValue();
            trend.add(new TrainDashboardChartResponse.BookingTrendPoint(label, bookingsByDay.getOrDefault(day, 0L),
                    Amounts.of(revenueByDay.getOrDefault(day, BigDecimal.ZERO))));
        }
        return new TrainDashboardChartResponse(trend);
    }

    /** The stored numbers of the days before today the caller may see; null when there is no store or it cannot be read. */
    private List<DailyBookingStat> storedDays(LocalDate from, LocalDate to) {
        if (stats == null || to.isBefore(from)) {
            return to.isBefore(from) ? List.of() : null;
        }
        try {
            return stats.read(TenantAccess.tenantId(), TenantAccess.unrestricted(), from, to);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private TrainDashboardSummaryResponse.RecentActivityItem toRecentActivity(TrainBooking b, UserSummary user) {
        TrainDashboardSummaryResponse.RecentActivityItem.Fare fare = new TrainDashboardSummaryResponse.RecentActivityItem.Fare(
                Amounts.of(nz(b.getTicketFare()), b.getTotalAmountCurrency()), Amounts.of(BigDecimal.ZERO, b.getTotalAmountCurrency()),
                Amounts.of(BigDecimal.ZERO, b.getTotalAmountCurrency()), Amounts.of(nz(b.getIrctcServiceCharge()), b.getTotalAmountCurrency()),
                Amounts.of(nz(b.getOurServiceCharge()), b.getTotalAmountCurrency()));
        String bookingStatus = bookingMapper.mapBookingStatus(b.getIrctcBookingStatus());
        String passengerFallback = AdminBookingConstants.LABEL_CONFIRMED.equals(bookingStatus) ? "CNF" : "WL";
        String name = user != null && user.name() != null ? user.name() : "";
        String phone = user != null && user.phone() != null ? user.phone() : orEmpty(b.getContactMobile());
        return new TrainDashboardSummaryResponse.RecentActivityItem(String.valueOf(b.getId()),
                b.getPnr() != null ? b.getPnr() : "—", name, phone, orEmpty(b.getUserId()), b.getTrainNo(),
                orEmpty(b.getTrainName()), b.getJourneyDate() != null ? b.getJourneyDate().toString() : null,
                b.getFromStn(), b.getFromStn(), b.getToStn(), b.getToStn(), b.getJClass(),
                bookingMapper.passengersWithoutIdNumbers(b.getPassengers(), passengerFallback),
                Amounts.of(nz(b.getTotalAmount()), b.getTotalAmountCurrency()), fare,
                bookingMapper.mapPaymentStatus(b.getLocalPaymentStatus()), "",
                b.getRazorpayPaymentId() != null && !b.getRazorpayPaymentId().isBlank() ? b.getRazorpayPaymentId()
                        : orEmpty(b.getTransactionId()),
                bookingStatus, b.getCreatedAt() != null ? b.getCreatedAt().toString() : null, b.getIrctcUserLogin(),
                orEmpty(b.getReservationId()), b.getBoardingPoint(), 0, b.getJQuota());
    }

    /** Percentage change, one decimal; 0 when the baseline is 0. */
    private static double delta(double today, double yesterday) {
        if (yesterday == 0) {
            return 0;
        }
        return Math.round(((today - yesterday) / yesterday) * 1000) / 10.0;
    }

    private static double percent(long part, long whole) {
        return whole > 0 ? Math.round(((double) part / whole) * 1000) / 10.0 : 0;
    }

    private static BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static String orEmpty(String s) {
        return s != null ? s : "";
    }
}
