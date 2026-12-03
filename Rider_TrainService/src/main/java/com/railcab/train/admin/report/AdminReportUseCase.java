package com.railcab.train.admin.report;

import com.railcab.train.admin.report.dto.ReportDtos.PerformanceReportResponse;
import com.railcab.train.admin.report.dto.ReportDtos.TdrReportResponse;
import com.railcab.train.admin.report.dto.ReportDtos.TrainClassDistributionResponse;

import java.util.List;

/** Train parts of the admin reports. */
public interface AdminReportUseCase {

    /** @return cancellations and refunds in the range */
    TdrReportResponse tdr(Query query);

    /** @return confirmation, cancellation and refund rates in the range */
    PerformanceReportResponse performance(Query query);

    /** @return bookings and revenue per class in the range */
    TrainClassDistributionResponse trainClassDistribution(Query query);

    /**
     * @param report the TDR report
     * @return CSV cells, one row per class
     */
    List<List<Object>> tdrCsvRows(TdrReportResponse report);

    /**
     * @param report the performance report
     * @return CSV cells, one summary row
     */
    List<List<Object>> performanceCsvRows(PerformanceReportResponse report);

    /**
     * @param fromDate first day (yyyy-MM-dd), default 30 days before {@code toDate}
     * @param toDate   last day (yyyy-MM-dd), default today (UTC)
     * @param grouping daily or monthly (default)
     */
    record Query(String fromDate, String toDate, String grouping) {

        /** @return true when the time series is bucketed per day */
        public boolean daily() {
            return "daily".equalsIgnoreCase(grouping);
        }
    }
}
