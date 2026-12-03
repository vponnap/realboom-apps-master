package com.railcab.train.reportjob;

import com.railcab.train.common.money.Money;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.admin.CsvWriter;
import com.railcab.train.admin.report.AdminReportConstants;
import com.railcab.train.admin.report.AdminReportUseCase;
import com.railcab.train.admin.report.dto.ReportDtos.TrainClassDistributionResponse;
import com.railcab.train.reportjob.persistence.ReportJob;
import org.springframework.stereotype.Component;

import java.util.List;

/** Generates the bytes of a job by calling the same report use case the synchronous endpoints use. */
@Component
public class ReportJobRenderer {

    private final AdminReportUseCase reports;
    private final ObjectMapper json;

    /**
     * @param reports the synchronous report logic
     * @param json    JSON writer
     */
    public ReportJobRenderer(AdminReportUseCase reports, ObjectMapper json) {
        this.reports = reports;
        this.json = json;
    }

    /**
     * @param job the job whose report is wanted
     * @return the file bytes in the job's format
     */
    public byte[] render(ReportJob job) {
        AdminReportUseCase.Query query =
                new AdminReportUseCase.Query(job.getFromDate().toString(), job.getToDate().toString(), job.getGrouping());
        boolean csv = job.getFormat() == ReportJobFormat.CSV;
        return switch (job.getKind()) {
            case TDR -> {
                var report = reports.tdr(query);
                yield csv ? CsvWriter.toBytes(AdminReportConstants.TDR_HEADERS, reports.tdrCsvRows(report)) : toJson(report);
            }
            case PERFORMANCE -> {
                var report = reports.performance(query);
                yield csv ? CsvWriter.toBytes(AdminReportConstants.PERFORMANCE_HEADERS, reports.performanceCsvRows(report))
                        : toJson(report);
            }
            case CLASS_DISTRIBUTION -> {
                TrainClassDistributionResponse report = reports.trainClassDistribution(query);
                yield csv ? CsvWriter.toBytes(ReportJobConstants.CLASS_DISTRIBUTION_HEADERS, classRows(report))
                        : toJson(report);
            }
        };
    }

    private static List<List<Object>> classRows(TrainClassDistributionResponse report) {
        return report.rows().stream()
                .map(r -> List.<Object>of(r.class_code(), r.name(), r.bookings(), Money.valueOf(r.revenue()))).toList();
    }

    private byte[] toJson(Object report) {
        try {
            return json.writeValueAsBytes(report);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise the report", e);
        }
    }
}
