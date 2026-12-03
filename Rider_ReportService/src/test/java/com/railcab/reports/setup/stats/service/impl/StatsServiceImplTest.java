package com.railcab.reports.setup.stats.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.FrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.setup.stats.dto.SwitchStatsReqVO;

/** The dashboard figures are counted from the report service's own store, for the period the frequency names (Asia/Kolkata days). */
class StatsServiceImplTest {

    private static final ZoneId KOLKATA = ZoneId.of("Asia/Kolkata");
    // 2026-10-24, 10:00 in Kolkata
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-24T04:30:00Z"), KOLKATA);

    private final ReportsMetadataRepository repository = mock(ReportsMetadataRepository.class);
    private final StatsServiceImpl service = new StatsServiceImpl(repository, CLOCK);

    private static ReportsMetadata report(ReportFormatEnum format, FileStatusEnum status) {
        ReportsMetadata report = new ReportsMetadata();
        report.setReportFormat(format);
        report.setFileStatus(status);
        return report;
    }

    private static SwitchStatsReqVO request(FrequencyEnum frequency) {
        SwitchStatsReqVO request = new SwitchStatsReqVO();
        request.setFrequencyEnum(frequency);
        return request;
    }

    @Test
    void theLastSevenDaysRunFromSixDaysAgoToTheEndOfTodayInKolkata() throws Exception {
        when(repository.findQueuedBetween(any(), any())).thenReturn(List.of());

        service.getReportsCountByType(request(FrequencyEnum.LAST_7_DAYS));

        verify(repository).findQueuedBetween(
                Instant.parse("2026-10-17T18:30:00Z"),   // 2026-10-18 00:00 Kolkata
                Instant.parse("2026-10-24T18:30:00Z"));  // 2026-10-25 00:00 Kolkata
    }

    @Test
    void theOtherPeriodsStartWhereTheirNamesSay() throws Exception {
        when(repository.findQueuedBetween(any(), any())).thenReturn(List.of());
        Instant endOfToday = Instant.parse("2026-10-24T18:30:00Z");

        service.getReportsCountByType(request(FrequencyEnum.LAST_24_HOURS));
        verify(repository).findQueuedBetween(Instant.parse("2026-10-23T18:30:00Z"), endOfToday);   // today
        service.getReportsCountByType(request(FrequencyEnum.LAST_30_DAYS));
        verify(repository).findQueuedBetween(Instant.parse("2026-09-24T18:30:00Z"), endOfToday);   // 29 days back from 2026-10-24: 2026-09-25 Kolkata
        service.getReportsCountByType(request(FrequencyEnum.CURRENT_MONTH));
        verify(repository).findQueuedBetween(Instant.parse("2026-09-30T18:30:00Z"), endOfToday);   // 2026-10-01
        service.getReportsCountByType(request(FrequencyEnum.CURRENT_YEAR));
        verify(repository).findQueuedBetween(Instant.parse("2025-12-31T18:30:00Z"), endOfToday);   // 2026-01-01
    }

    @Test
    void aFrequencyThatIsNotAPeriodOfDaysIsRefusedWithoutReadingAnything() {
        assertThatThrownBy(() -> service.getReportsCountByType(request(FrequencyEnum.CUSTOM)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(ReportsConstants.ERR_UNSUPPORTED_FREQUENCY);

        verify(repository, never()).findQueuedBetween(any(), any());
    }

    @Test
    void theCountsSplitReportsAndFailuresByFormat() throws Exception {
        when(repository.findQueuedBetween(any(), any())).thenReturn(List.of(
                report(ReportFormatEnum.CSV, FileStatusEnum.FAILED),
                report(ReportFormatEnum.CSV, FileStatusEnum.GENERATED),
                report(ReportFormatEnum.PDF, FileStatusEnum.GENERATED),
                report(ReportFormatEnum.XLSX, FileStatusEnum.FAILED)));

        Map<String, Object> counts = service.getReportsCountByType(request(FrequencyEnum.LAST_7_DAYS));

        assertThat(counts).containsEntry(ReportsConstants.TOTAL_REPORTS_GENERATED, 4L)
                .containsEntry(ReportsConstants.TOTAL_REPORTS_FAILED, 2L)
                .containsEntry(ReportsConstants.CSV_GENERATED_COUNT, 2L)
                .containsEntry(ReportsConstants.CSV_FAILED_COUNT, 1L)
                .containsEntry(ReportsConstants.PDF_GENERATED_COUNT, 1L)
                .containsEntry(ReportsConstants.PDF_FAILED_COUNT, 0L)
                .containsEntry(ReportsConstants.XLSX_GENERATED_COUNT, 1L)
                .containsEntry(ReportsConstants.XLSX_FAILED_COUNT, 1L);
    }

    @Test
    void aStoreThatAnswersNothingGivesZeroCounts() throws Exception {
        when(repository.findQueuedBetween(any(), any())).thenReturn(null);

        assertThat(service.getReportsCountByType(request(FrequencyEnum.LAST_7_DAYS)))
                .containsEntry(ReportsConstants.TOTAL_REPORTS_GENERATED, 0L);
    }
}
