package com.railcab.train.admin.report;

import com.railcab.train.admin.report.AdminReportUseCase.Query;
import com.railcab.train.admin.report.dto.ReportDtos.PerformanceReportResponse;
import com.railcab.train.admin.report.dto.ReportDtos.TdrReportResponse;
import com.railcab.train.admin.report.dto.ReportDtos.TrainClassDistributionResponse;
import com.railcab.train.booking.repository.PerformanceStats;
import com.railcab.train.booking.repository.PerformanceTimeRow;
import com.railcab.train.booking.repository.TdrSummaryStats;
import com.railcab.train.booking.repository.TdrTimeRow;
import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.booking.repository.TrainClassStatsRow;
import com.railcab.train.common.TrainException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminReportServiceTest {

    private TrainBookingRepository repo;
    private AdminReportService service;

    @BeforeEach
    void setUp() {
        repo = mock(TrainBookingRepository.class);
        service = new AdminReportService(repo);
    }

    private static OffsetDateTime at(String iso) {
        return OffsetDateTime.parse(iso + "T10:00:00Z");
    }

    @Test
    void tdrDailyBucketsFillEmptyDaysAndFormatMoney() {
        when(repo.findTdrSummaryBetween(any(), any())).thenReturn(new TdrSummaryStats(3, 2, 1, null));
        when(repo.findTdrTimeSeriesBetween(any(), any())).thenReturn(List.of(
                new TdrTimeRow(at("2030-01-01"), "REFUNDED"), new TdrTimeRow(at("2030-01-01"), "PAID"),
                new TdrTimeRow(at("2030-01-03"), "refunded")));
        when(repo.findCancelledClassStatsBetween(any(), any())).thenReturn(List.of(
                new TrainClassStatsRow("SL", 2, new BigDecimal("10.5")), new TrainClassStatsRow(null, 1, null)));

        TdrReportResponse r = service.tdr(new Query("2030-01-01", "2030-01-03", "daily"));

        assertThat(r.period().from()).isEqualTo("2030-01-01");
        assertThat(r.period().to()).isEqualTo("2030-01-03");
        assertThat(r.summary().total_cancelled()).isEqualTo(3);
        assertThat(r.summary().total_refund_value().value()).isEqualByComparingTo("0.00");
        assertThat(r.timeSeries()).extracting(TdrReportResponse.TimeSeriesRow::period)
                .containsExactly("2030-01-01", "2030-01-02", "2030-01-03");
        assertThat(r.timeSeries()).extracting(TdrReportResponse.TimeSeriesRow::cancelled).containsExactly(2L, 0L, 1L);
        assertThat(r.timeSeries()).extracting(TdrReportResponse.TimeSeriesRow::refunded).containsExactly(1L, 0L, 1L);
        assertThat(r.byClass()).extracting(TdrReportResponse.ClassRow::travel_class).containsExactly("SL", "—");
        assertThat(r.byClass().get(0).refund_value().value()).isEqualByComparingTo("10.50");

        assertThat(service.tdrCsvRows(r)).hasSize(2);
        assertThat(service.tdrCsvRows(r).get(0)).startsWith("SL", 2L);
    }

    @Test
    void tdrMonthlyBucketsSpanMonths() {
        when(repo.findTdrSummaryBetween(any(), any())).thenReturn(new TdrSummaryStats(0, 0, 0, BigDecimal.ONE));
        when(repo.findTdrTimeSeriesBetween(any(), any())).thenReturn(List.of(new TdrTimeRow(at("2030-02-10"), null)));
        when(repo.findCancelledClassStatsBetween(any(), any())).thenReturn(List.of());
        TdrReportResponse r = service.tdr(new Query("2030-01-15", "2030-03-02", "monthly"));
        assertThat(r.timeSeries()).extracting(TdrReportResponse.TimeSeriesRow::period)
                .containsExactly("2030-01", "2030-02", "2030-03");
        assertThat(r.timeSeries().get(1).cancelled()).isEqualTo(1);
        assertThat(r.timeSeries().get(1).refunded()).isZero();
    }

    @Test
    void performanceComputesRatesAndSeries() {
        when(repo.findPerformanceStatsBetween(any(), any())).thenReturn(new PerformanceStats(8, 4, 2, 1));
        when(repo.findPerformanceTimeSeriesBetween(any(), any())).thenReturn(List.of(
                new PerformanceTimeRow(at("2030-01-01"), "cnf", "PAID"),
                new PerformanceTimeRow(at("2030-01-01"), "CANCELLED", "REFUNDED"),
                new PerformanceTimeRow(at("2030-01-01"), "PARTIALLY_CANCELLED", "PAID"),
                new PerformanceTimeRow(at("2030-01-01"), null, null)));
        PerformanceReportResponse r = service.performance(new Query("2030-01-01", "2030-01-02", "daily"));
        assertThat(r.summary().total_bookings()).isEqualTo(8);
        assertThat(r.summary().auto_confirm_rate()).isEqualTo(50.0);
        assertThat(r.summary().cancellation_rate()).isEqualTo(25.0);
        assertThat(r.summary().refund_completion_rate()).isEqualTo(50.0);
        assertThat(r.timeSeries().get(0).auto_confirm_sla()).isEqualTo(25.0);
        assertThat(r.timeSeries().get(0).refund_sla()).isEqualTo(50.0);
        assertThat(r.timeSeries().get(1).auto_confirm_sla()).isZero();
        assertThat(service.performanceCsvRows(r)).hasSize(1);
        assertThat(service.performanceCsvRows(r).get(0)).containsExactly(8L, 50.0, 25.0, 50.0);
    }

    @Test
    void performanceWithNoBookingsHasZeroRates() {
        when(repo.findPerformanceStatsBetween(any(), any())).thenReturn(new PerformanceStats(0, 0, 0, 0));
        when(repo.findPerformanceTimeSeriesBetween(any(), any())).thenReturn(List.of());
        PerformanceReportResponse r = service.performance(new Query("2030-01-01", "2030-01-01", "daily"));
        assertThat(r.summary().auto_confirm_rate()).isZero();
        assertThat(r.summary().refund_completion_rate()).isZero();
    }

    @Test
    void classDistributionUsesLabelsWithFallback() {
        when(repo.findClassDistributionBetween(any(), any())).thenReturn(List.of(
                new TrainClassStatsRow("3A", 5, new BigDecimal("100")), new TrainClassStatsRow("XX", 1, null),
                new TrainClassStatsRow(null, 1, null)));
        TrainClassDistributionResponse r = service.trainClassDistribution(new Query("2030-01-01", "2030-01-31", null));
        assertThat(r.rows()).extracting(TrainClassDistributionResponse.Row::name)
                .containsExactly("AC 3 Tier", "XX", "—");
        assertThat(r.rows().get(0).revenue().value()).isEqualByComparingTo("100.00");
    }

    @Test
    void defaultRangeIsThirtyDaysBeforeTheEnd() {
        when(repo.findClassDistributionBetween(any(), any())).thenReturn(List.of());
        TrainClassDistributionResponse r = service.trainClassDistribution(new Query(null, " ", null));
        assertThat(LocalDate.parse(r.period().to()).minusDays(30).toString()).isEqualTo(r.period().from());
    }

    @Test
    void invalidOrReversedDatesAreRejected() {
        assertThatThrownBy(() -> service.trainClassDistribution(new Query("garbage", null, null)))
                .isInstanceOf(TrainException.class).hasMessageContaining("from_date");
        assertThatThrownBy(() -> service.trainClassDistribution(new Query(null, "13-13-2030", null)))
                .isInstanceOf(TrainException.class).hasMessageContaining("to_date");
        assertThatThrownBy(() -> service.trainClassDistribution(new Query("2030-02-01", "2030-01-01", null)))
                .isInstanceOf(TrainException.class).hasMessageContaining("must not be after");
    }
}
