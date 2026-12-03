package com.railcab.train.reportjob;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.train.admin.report.AdminReportUseCase;
import com.railcab.train.admin.report.dto.ReportDtos.ReportPeriod;
import com.railcab.train.admin.report.dto.ReportDtos.TrainClassDistributionResponse;
import com.railcab.train.reportjob.persistence.ReportJob;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReportJobRendererTest {

    private final AdminReportUseCase reports = mock(AdminReportUseCase.class);
    private final ReportJobRenderer renderer = new ReportJobRenderer(reports, new ObjectMapper().findAndRegisterModules());

    private static ReportJob job(ReportJobKind kind, ReportJobFormat format) {
        ReportJob job = new ReportJob();
        job.setKind(kind);
        job.setFormat(format);
        job.setFromDate(LocalDate.parse("2026-09-01"));
        job.setToDate(LocalDate.parse("2026-09-30"));
        job.setGrouping("daily");
        return job;
    }

    private void classDistribution() {
        when(reports.trainClassDistribution(any())).thenReturn(new TrainClassDistributionResponse(
                new ReportPeriod("2026-09-01", "2026-09-30"),
                List.of(new TrainClassDistributionResponse.Row("SL", "Sleeper Class", 4, com.railcab.train.common.money.Money.of(new BigDecimal("1200.50"), "INR")))));
    }

    @Test
    void classDistributionCsvHasHeaderAndOneRowPerClass() {
        classDistribution();
        String csv = new String(renderer.render(job(ReportJobKind.CLASS_DISTRIBUTION, ReportJobFormat.CSV)),
                StandardCharsets.UTF_8);
        assertThat(csv).isEqualTo("Class Code,Class Name,Bookings,Revenue (INR)\r\nSL,Sleeper Class,4,1200.50\r\n");
    }

    @Test
    void jsonIsTheSameShapeAsTheSynchronousEndpoint() {
        classDistribution();
        String json = new String(renderer.render(job(ReportJobKind.CLASS_DISTRIBUTION, ReportJobFormat.JSON)),
                StandardCharsets.UTF_8);
        assertThat(json).contains("\"class_code\":\"SL\"").contains("\"period\"");
    }

    @Test
    void theQueryCarriesTheJobsRangeAndGrouping() {
        classDistribution();
        renderer.render(job(ReportJobKind.CLASS_DISTRIBUTION, ReportJobFormat.CSV));
        org.mockito.Mockito.verify(reports).trainClassDistribution(
                new AdminReportUseCase.Query("2026-09-01", "2026-09-30", "daily"));
    }
}
