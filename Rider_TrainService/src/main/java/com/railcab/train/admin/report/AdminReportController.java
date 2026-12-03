package com.railcab.train.admin.report;

import com.railcab.train.admin.CsvWriter;
import com.railcab.train.admin.report.dto.ReportDtos.PerformanceReportResponse;
import com.railcab.train.admin.report.dto.ReportDtos.TdrReportResponse;
import com.railcab.train.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** Train parts of the admin reports. {@code format=csv} downloads a CSV, anything else returns JSON. */
@RestController
@RequestMapping("/api/v1/train/admin/reports")
@Tag(name = "Admin train reports", description = "Cancellation, performance and class distribution reports.")
public class AdminReportController {

    private final AdminReportUseCase reports;

    /** @param reports the report use case */
    public AdminReportController(AdminReportUseCase reports) {
        this.reports = reports;
    }

    /** Cancellations and refunds. */
    @Operation(summary = "TDR report")
    @GetMapping("/tdr")
    public ResponseEntity<?> tdr(@RequestParam(name = "from_date", required = false) String fromDate,
                                 @RequestParam(name = "to_date", required = false) String toDate,
                                 @RequestParam(required = false) String grouping,
                                 @RequestParam(required = false) String format) {
        TdrReportResponse report = reports.tdr(new AdminReportUseCase.Query(fromDate, toDate, grouping));
        if ("csv".equalsIgnoreCase(format)) {
            return csv("tdr-report", AdminReportConstants.TDR_HEADERS, reports.tdrCsvRows(report));
        }
        return ResponseEntity.ok(CommonResponseObject.success(report));
    }

    /** Confirmation, cancellation and refund rates. */
    @Operation(summary = "Performance report")
    @GetMapping("/performance")
    public ResponseEntity<?> performance(@RequestParam(name = "from_date", required = false) String fromDate,
                                         @RequestParam(name = "to_date", required = false) String toDate,
                                         @RequestParam(required = false) String grouping,
                                         @RequestParam(required = false) String format) {
        PerformanceReportResponse report = reports.performance(new AdminReportUseCase.Query(fromDate, toDate, grouping));
        if ("csv".equalsIgnoreCase(format)) {
            return csv("performance-report", AdminReportConstants.PERFORMANCE_HEADERS, reports.performanceCsvRows(report));
        }
        return ResponseEntity.ok(CommonResponseObject.success(report));
    }

    /** Bookings and revenue per class (JSON only). */
    @Operation(summary = "Train class distribution")
    @GetMapping("/train-class-distribution")
    public ResponseEntity<CommonResponseObject> trainClassDistribution(
            @RequestParam(name = "from_date", required = false) String fromDate,
            @RequestParam(name = "to_date", required = false) String toDate,
            @RequestParam(required = false) String grouping) {
        return ResponseEntity.ok(CommonResponseObject.success(
                reports.trainClassDistribution(new AdminReportUseCase.Query(fromDate, toDate, grouping))));
    }

    private static ResponseEntity<byte[]> csv(String name, List<String> headers, List<List<Object>> rows) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "-" + LocalDate.now() + ".csv\"")
                .body(CsvWriter.toBytes(headers, rows));
    }
}
