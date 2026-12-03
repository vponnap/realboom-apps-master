package com.railcab.reports.setup.stats.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.query.Criteria;

import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.FrequencyEnum;
import com.railcab.reports.constants.EnumHelper.GraphEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.setup.stats.dto.ActiveProductResponse;
import com.railcab.reports.setup.stats.dto.SwitchStatsReqVO;

class StatsServiceImplAnalyticsTest {

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");

    private ReportsMetadataRepository repository;
    private StatsServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = mock(ReportsMetadataRepository.class);
        service = new StatsServiceImpl(repository, Clock.fixed(Instant.now(), KOLKATA));
    }

    private static SwitchStatsReqVO request(FrequencyEnum frequency, GraphEnum graph, ReportFormatEnum format) {
        SwitchStatsReqVO req = new SwitchStatsReqVO();
        req.setFrequencyEnum(frequency);
        req.setGraphName(graph);
        req.setReportFormat(format);
        return req;
    }

    private static ReportsMetadata report(String product, ReportFormatEnum format, FileStatusEnum fileStatus,
            DeliveryStatus delivery, String date, String time) {
        ReportsMetadata m = new ReportsMetadata();
        m.setId("id-" + date + time);
        m.setProductName(product);
        m.setReportFormat(format);
        m.setFileStatus(fileStatus);
        m.setDeliveryStatus(delivery);
        m.setFileGeneratedDate(date);
        m.setFileGeneratedTime(time);
        return m;
    }

    private void stored(ReportsMetadata... reports) {
        when(repository.findQueuedBetween(any(), any())).thenReturn(List.of(reports));
    }

    @SuppressWarnings("unchecked")
    private static List<Integer> series(Map<String, Object> chart, int index) {
        List<Map<String, Object>> data = (List<Map<String, Object>>) chart.get("data");
        return (List<Integer>) data.get(index).get("data");
    }

    // ------------------------------------------------------------------ slots

    @Test
    void dailyReportsAreBucketedIntoTwoHourSlots() throws Exception {
        stored(report("P", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, null, "2026-10-24", "05:30:00"),
                report("P", ReportFormatEnum.CSV, FileStatusEnum.FAILED, null, "2026-10-24", "23:59:59"),
                report("P", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, null, "not-a-date", "01:00:00"),
                report("P", ReportFormatEnum.PDF, FileStatusEnum.GENERATED, null, "2026-10-24", "01:00:00"));

        Map<String, Object> chart = service.buildReportsByTwoHourSlots(
                request(FrequencyEnum.LAST_24_HOURS, GraphEnum.REPORTS_BY_SLOTS, ReportFormatEnum.CSV));

        assertThat((List<?>) chart.get("labels")).hasSize(12);
        assertThat(series(chart, 0).get(2)).isEqualTo(1);
        assertThat(series(chart, 1).get(11)).isEqualTo(1);
        assertThat(series(chart, 0).stream().mapToInt(Integer::intValue).sum()).isEqualTo(1);
    }

    @Test
    void weeklyMonthlyAndYearlyBucketsFollowTheCalendar() throws Exception {
        stored(report("P", ReportFormatEnum.XLSX, FileStatusEnum.GENERATED, null, "2026-10-19", "00:00:00"),
                report("P", ReportFormatEnum.XLSX, FileStatusEnum.GENERATED, null, "2026-10-25", "00:00:00"),
                report("P", ReportFormatEnum.XLSX, FileStatusEnum.FAILED, null, "2026-12-31", "00:00:00"));

        Map<String, Object> weekly = service.buildReportsByTwoHourSlots(
                request(FrequencyEnum.LAST_7_DAYS, GraphEnum.REPORTS_BY_SLOTS, ReportFormatEnum.XLSX));
        assertThat(series(weekly, 0).get(0)).isEqualTo(1);
        assertThat(series(weekly, 0).get(6)).isEqualTo(1);

        Map<String, Object> monthly = service.buildReportsByTwoHourSlots(
                request(FrequencyEnum.CURRENT_MONTH, GraphEnum.REPORTS_BY_SLOTS, ReportFormatEnum.XLSX));
        assertThat(series(monthly, 0).get(2)).isEqualTo(1);
        assertThat(series(monthly, 0).get(3)).isEqualTo(1);
        assertThat(series(monthly, 1).get(3)).isEqualTo(1);
        Map<String, Object> thirty = service.buildReportsByTwoHourSlots(
                request(FrequencyEnum.LAST_30_DAYS, GraphEnum.REPORTS_BY_SLOTS, ReportFormatEnum.XLSX));
        assertThat((List<?>) thirty.get("labels")).isNotEmpty();

        Map<String, Object> yearly = service.buildReportsByTwoHourSlots(
                request(FrequencyEnum.CURRENT_YEAR, GraphEnum.REPORTS_BY_SLOTS, ReportFormatEnum.XLSX));
        assertThat(series(yearly, 0).get(9)).isEqualTo(2);
        assertThat(series(yearly, 1).get(11)).isEqualTo(1);
    }

    @Test
    void unsupportedFrequenciesAreRefused() {
        assertThatThrownBy(() -> service.buildReportsByTwoHourSlots(
                request(FrequencyEnum.CUSTOM, GraphEnum.REPORTS_BY_SLOTS, ReportFormatEnum.CSV)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.buildCriteriaByFrequency(FrequencyEnum.TODAY))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ------------------------------------------------------------------ products

    @Test
    void activeProductsAreRankedBySuccessRate() {
        String today = LocalDate.now(KOLKATA).toString();
        stored(report("GOOD", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, DeliveryStatus.SENT, today, "01:00:00"),
                report("GOOD", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, DeliveryStatus.UPLOADED, today, "02:00:00"),
                report("MIXED", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, DeliveryStatus.SENT, today, "01:00:00"),
                report("MIXED", ReportFormatEnum.CSV, FileStatusEnum.FAILED, DeliveryStatus.FAILED, today, "01:00:00"),
                report("MIXED", ReportFormatEnum.CSV, FileStatusEnum.FAILED, null, today, "01:00:00"),
                report("OLD", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, DeliveryStatus.SENT, "2001-01-01", "01:00:00"),
                report("UNDATED", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, DeliveryStatus.SENT, null, null),
                report("BROKEN", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, DeliveryStatus.SENT, "garbage", null));

        List<ActiveProductResponse> products = service.getTodayActiveProducts(
                request(FrequencyEnum.LAST_7_DAYS, null, null));

        assertThat(products).extracting(ActiveProductResponse::getProductName).containsExactly("GOOD", "MIXED");
        assertThat(products.get(0).getSuccessRate()).isEqualTo(100.0);
        assertThat(products.get(1).getTotal()).isEqualTo(3);
        assertThat(products.get(1).getSuccessRate()).isEqualTo(33.0);
    }

    @Test
    void activeProductsForEveryPeriodAndFailureCases() {
        String today = LocalDate.now(KOLKATA).toString();
        stored(report("P", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, DeliveryStatus.SENT, today, "01:00:00"));
        for (FrequencyEnum f : List.of(FrequencyEnum.LAST_24_HOURS, FrequencyEnum.LAST_30_DAYS,
                FrequencyEnum.CURRENT_MONTH, FrequencyEnum.CURRENT_YEAR)) {
            assertThat(service.getTodayActiveProducts(request(f, null, null))).hasSize(1);
        }
        assertThat(service.getTodayActiveProducts(request(FrequencyEnum.CUSTOM, null, null))).isEmpty();

        when(repository.findQueuedBetween(any(), any())).thenReturn(List.of());
        assertThat(service.getTodayActiveProducts(request(FrequencyEnum.LAST_7_DAYS, null, null))).isEmpty();
        when(repository.findQueuedBetween(any(), any())).thenReturn(null);
        assertThat(service.getTodayActiveProducts(request(FrequencyEnum.LAST_7_DAYS, null, null))).isEmpty();
    }

    // ------------------------------------------------------------------ channels and distribution

    @Test
    void deliveryChannelPerformanceCountsSentUploadedAndFailedDeliveries() {
        stored(report("P", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, DeliveryStatus.SENT, "2026-10-24", "01:00:00"),
                report("P", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, DeliveryStatus.UPLOADED, "2026-10-24", "01:00:00"),
                report("P", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, DeliveryStatus.FAILED, "2026-10-24", "01:00:00"),
                report("P", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, DeliveryStatus.PENDING, "2026-10-24", "01:00:00"),
                report("P", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, null, "2026-10-24", "01:00:00"));
        SwitchStatsReqVO req = request(FrequencyEnum.LAST_7_DAYS, GraphEnum.DELIVERY_CHANNEL_PERFORMANCE, null);

        List<Map<String, Object>> raw = service.getDeliveryChannelPerformance(req);
        Map<String, Object> chart = service.buildDeliveryChannelPerformance(req);

        assertThat(raw).hasSize(1);
        assertThat(raw.get(0)).containsEntry("successCount", 2L).containsEntry("failedCount", 1L);
        assertThat(chart).containsKeys("xaxis", "data");
    }

    @Test
    void emptyOrFailingDeliveryStatisticsGiveEmptyCharts() {
        when(repository.findQueuedBetween(any(), any())).thenReturn(List.of());
        SwitchStatsReqVO req = request(FrequencyEnum.LAST_7_DAYS, GraphEnum.DELIVERY_CHANNEL_PERFORMANCE, null);
        assertThat(service.getDeliveryChannelPerformance(req)).isEmpty();
        assertThat(service.buildDeliveryChannelPerformance(req)).containsEntry("labels", List.of());

        assertThat(service.getDeliveryChannelPerformance(request(FrequencyEnum.CUSTOM, null, null))).isEmpty();
    }

    @Test
    void reportTypeDistributionCountsEachFormat() throws Exception {
        stored(report("P", ReportFormatEnum.CSV, null, null, null, null), report("P", ReportFormatEnum.CSV, null, null, null, null),
                report("P", ReportFormatEnum.XLSX, null, null, null, null),
                report("P", ReportFormatEnum.PDF, null, null, null, null), report("P", null, null, null, null, null));

        Map<String, Object> distribution = service.getTodayReportTypeDistribution(
                request(FrequencyEnum.LAST_7_DAYS, GraphEnum.REPORT_TYPE_DISTRIBUTION, null));

        assertThat(distribution.get("data")).isEqualTo(List.of("2", "1", "1"));
    }

    @Test
    void theUnifiedEntryPointDispatchesByGraph() throws Exception {
        stored(report("P", ReportFormatEnum.CSV, FileStatusEnum.GENERATED, DeliveryStatus.SENT, "2026-10-24", "01:00:00"));

        assertThat(service.getUnifiedReportAnalytics(
                request(FrequencyEnum.LAST_7_DAYS, GraphEnum.DELIVERY_CHANNEL_PERFORMANCE, null))).containsKey("xaxis");
        assertThat(service.getUnifiedReportAnalytics(
                request(FrequencyEnum.LAST_7_DAYS, GraphEnum.REPORTS_BY_SLOTS, ReportFormatEnum.CSV))).containsKey("labels");
        assertThat(service.getUnifiedReportAnalytics(
                request(FrequencyEnum.LAST_7_DAYS, GraphEnum.REPORT_TYPE_DISTRIBUTION, null))).containsKey("data");
    }

    @Test
    void criteriaCoverEveryPeriodFromItsStartToToday() {
        for (FrequencyEnum f : List.of(FrequencyEnum.LAST_24_HOURS, FrequencyEnum.LAST_7_DAYS, FrequencyEnum.LAST_30_DAYS,
                FrequencyEnum.CURRENT_MONTH, FrequencyEnum.CURRENT_YEAR)) {
            Criteria criteria = service.buildCriteriaByFrequency(f);
            Document query = criteria.getCriteriaObject();
            assertThat(query).containsKey("fileGeneratedDate");
        }
    }
}
