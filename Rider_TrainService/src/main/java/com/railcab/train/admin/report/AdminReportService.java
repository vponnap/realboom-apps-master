package com.railcab.train.admin.report;

import com.railcab.train.common.money.Money;
import com.railcab.train.common.money.Amounts;
import com.railcab.train.admin.report.dto.ReportDtos.PerformanceReportResponse;
import com.railcab.train.admin.report.dto.ReportDtos.ReportPeriod;
import com.railcab.train.admin.report.dto.ReportDtos.TdrReportResponse;
import com.railcab.train.admin.report.dto.ReportDtos.TrainClassDistributionResponse;
import com.railcab.train.booking.repository.PerformanceStats;
import com.railcab.train.booking.repository.PerformanceTimeRow;
import com.railcab.train.booking.repository.TdrSummaryStats;
import com.railcab.train.booking.repository.TdrTimeRow;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.booking.repository.TrainClassStatsRow;
import com.railcab.train.common.TrainException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Implements {@link AdminReportUseCase}. Unlike the Aditya version, train amounts are rupees and are not
 * divided by 100 (that was a paise assumption copied from the cab side).
 */
@Service
public class AdminReportService implements AdminReportUseCase {

    private static final DateTimeFormatter DAILY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter MONTHLY_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM");

    private final TrainBookingRepository bookings;

    /** @param bookings booking port with the report aggregates */
    public AdminReportService(TrainBookingRepository bookings) {
        this.bookings = bookings;
    }

    /** The resolved reporting window. */
    private record DateRange(OffsetDateTime from, OffsetDateTime to) {
        ReportPeriod period() {
            return new ReportPeriod(from.toLocalDate().toString(), to.toLocalDate().toString());
        }
    }

    @Override
    public TdrReportResponse tdr(Query query) {
        DateRange range = range(query);
        TdrSummaryStats stats = bookings.findTdrSummaryBetween(range.from(), range.to());
        TdrReportResponse.Summary summary = new TdrReportResponse.Summary(stats.totalCancelled(), stats.refundProcessed(),
                stats.pendingRefund(), Amounts.of(money(stats.totalRefundValue())));

        Map<String, long[]> byPeriod = new LinkedHashMap<>();
        for (TdrTimeRow row : bookings.findTdrTimeSeriesBetween(range.from(), range.to())) {
            long[] bucket = byPeriod.computeIfAbsent(bucketKey(row.createdAt(), query.daily()), k -> new long[2]);
            bucket[0]++;
            if ("REFUNDED".equalsIgnoreCase(row.localPaymentStatus())) {
                bucket[1]++;
            }
        }
        List<TdrReportResponse.TimeSeriesRow> timeSeries = periods(range, query.daily()).stream().map(p -> {
            long[] b = byPeriod.getOrDefault(p, new long[2]);
            return new TdrReportResponse.TimeSeriesRow(p, b[0], b[1]);
        }).toList();

        List<TdrReportResponse.ClassRow> byClass = bookings.findCancelledClassStatsBetween(range.from(), range.to()).stream()
                .map(r -> new TdrReportResponse.ClassRow(classCode(r), r.count(), Amounts.of(money(r.amount())))).toList();
        return new TdrReportResponse(range.period(), summary, timeSeries, byClass);
    }

    @Override
    public PerformanceReportResponse performance(Query query) {
        DateRange range = range(query);
        PerformanceStats stats = bookings.findPerformanceStatsBetween(range.from(), range.to());
        PerformanceReportResponse.Summary summary = new PerformanceReportResponse.Summary(stats.total(),
                percent(stats.confirmed(), stats.total()), percent(stats.cancelled(), stats.total()),
                percent(stats.refunded(), stats.cancelled()));

        Map<String, long[]> byPeriod = new LinkedHashMap<>();
        for (PerformanceTimeRow row : bookings.findPerformanceTimeSeriesBetween(range.from(), range.to())) {
            long[] bucket = byPeriod.computeIfAbsent(bucketKey(row.createdAt(), query.daily()), k -> new long[4]);
            String status = row.irctcBookingStatus() == null ? "" : row.irctcBookingStatus().toUpperCase(Locale.ROOT);
            boolean confirmed = AdminReportConstants.CONFIRMED_STATUSES.contains(status);
            boolean cancelled = AdminReportConstants.CANCELLED_STATUSES.contains(status);
            bucket[0]++;
            if (confirmed) {
                bucket[1]++;
            }
            if (cancelled) {
                bucket[2]++;
            }
            if (cancelled && "REFUNDED".equalsIgnoreCase(row.localPaymentStatus())) {
                bucket[3]++;
            }
        }
        List<PerformanceReportResponse.TimeSeriesRow> timeSeries = periods(range, query.daily()).stream().map(p -> {
            long[] b = byPeriod.getOrDefault(p, new long[4]);
            return new PerformanceReportResponse.TimeSeriesRow(p, percent(b[1], b[0]), percent(b[3], b[2]));
        }).toList();
        return new PerformanceReportResponse(range.period(), summary, timeSeries);
    }

    @Override
    public TrainClassDistributionResponse trainClassDistribution(Query query) {
        DateRange range = range(query);
        List<TrainClassDistributionResponse.Row> rows = bookings.findClassDistributionBetween(range.from(), range.to()).stream()
                .map(r -> {
                    String code = classCode(r);
                    return new TrainClassDistributionResponse.Row(code,
                            AdminReportConstants.TRAIN_CLASS_LABELS.getOrDefault(code, code), r.count(), Amounts.of(money(r.amount())));
                }).toList();
        return new TrainClassDistributionResponse(range.period(), rows);
    }

    @Override
    public List<List<Object>> tdrCsvRows(TdrReportResponse report) {
        List<List<Object>> rows = new ArrayList<>();
        for (TdrReportResponse.ClassRow r : report.byClass()) {
            rows.add(List.of(r.travel_class(), r.cancelled_count(), Money.valueOf(r.refund_value())));
        }
        return rows;
    }

    @Override
    public List<List<Object>> performanceCsvRows(PerformanceReportResponse report) {
        PerformanceReportResponse.Summary s = report.summary();
        return List.of(List.of(s.total_bookings(), s.auto_confirm_rate(), s.cancellation_rate(), s.refund_completion_rate()));
    }

    private DateRange range(Query query) {
        OffsetDateTime to = hasText(query.toDate())
                ? parse(query.toDate(), "to_date").atTime(23, 59, 59, 999_000_000).atOffset(ZoneOffset.UTC)
                : OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime from = hasText(query.fromDate())
                ? parse(query.fromDate(), "from_date").atStartOfDay().atOffset(ZoneOffset.UTC)
                : to.toLocalDate().minusDays(AdminReportConstants.DEFAULT_RANGE_DAYS).atStartOfDay().atOffset(ZoneOffset.UTC);
        if (from.isAfter(to)) {
            throw new TrainException("from_date must not be after to_date");
        }
        return new DateRange(from, to);
    }

    /** Every day or month of the range, so empty periods show as zero. */
    private static List<String> periods(DateRange range, boolean daily) {
        List<String> result = new ArrayList<>();
        OffsetDateTime cursor = floor(range.from(), daily);
        OffsetDateTime end = floor(range.to(), daily);
        while (!cursor.isAfter(end)) {
            result.add(cursor.format(daily ? DAILY_FORMAT : MONTHLY_FORMAT));
            cursor = daily ? cursor.plusDays(1) : cursor.plusMonths(1);
        }
        return result;
    }

    private static OffsetDateTime floor(OffsetDateTime t, boolean daily) {
        OffsetDateTime day = t.withOffsetSameInstant(ZoneOffset.UTC).truncatedTo(ChronoUnit.DAYS);
        return daily ? day : day.withDayOfMonth(1);
    }

    private static String bucketKey(OffsetDateTime t, boolean daily) {
        return t.withOffsetSameInstant(ZoneOffset.UTC).format(daily ? DAILY_FORMAT : MONTHLY_FORMAT);
    }

    private static LocalDate parse(String raw, String name) {
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw new TrainException(name + " must be a date in yyyy-MM-dd format");
        }
    }

    private static double percent(long numerator, long denominator) {
        return denominator > 0 ? Math.round(((double) numerator / denominator) * 1000) / 10.0 : 0;
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static String classCode(TrainClassStatsRow row) {
        return row.jClass() != null ? row.jClass() : "—";
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
