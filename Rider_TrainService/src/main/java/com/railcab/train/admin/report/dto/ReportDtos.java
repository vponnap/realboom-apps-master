package com.railcab.train.admin.report.dto;

import com.railcab.train.common.money.Money;
import java.math.BigDecimal;
import java.util.List;

/** Response shapes of the train admin reports. Field names follow the Aditya admin API. */
public final class ReportDtos {

    private ReportDtos() {
    }

    /** The reported date range, yyyy-MM-dd. */
    public record ReportPeriod(String from, String to) {
    }

    /** Cancellation / refund (TDR) report. Amounts are rupees. */
    public record TdrReportResponse(ReportPeriod period, Summary summary, List<TimeSeriesRow> timeSeries,
                                    List<ClassRow> byClass) {

        /** Totals over the period. */
        public record Summary(long total_cancelled, long refund_processed, long pending_refund,
                              Money total_refund_value) {
        }

        /** One day or month. */
        public record TimeSeriesRow(String period, long cancelled, long refunded) {
        }

        /** Cancellations of one travel class. */
        public record ClassRow(String travel_class, long cancelled_count, Money refund_value) {
        }
    }

    /** Train booking performance report (train fields only; the cab driver fields are not part of this service). */
    public record PerformanceReportResponse(ReportPeriod period, Summary summary, List<TimeSeriesRow> timeSeries) {

        /** Rates are percentages with one decimal. */
        public record Summary(long total_bookings, double auto_confirm_rate, double cancellation_rate,
                              double refund_completion_rate) {
        }

        /** One day or month. */
        public record TimeSeriesRow(String period, double auto_confirm_sla, double refund_sla) {
        }
    }

    /** Bookings and revenue per travel class. */
    public record TrainClassDistributionResponse(ReportPeriod period, List<Row> rows) {

        /** One travel class. */
        public record Row(String class_code, String name, long bookings, Money revenue) {
        }
    }
}
