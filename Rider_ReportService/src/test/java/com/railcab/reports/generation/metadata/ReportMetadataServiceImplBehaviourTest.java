package com.railcab.reports.generation.metadata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CancellationException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.RetryStatus;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;

class ReportMetadataServiceImplBehaviourTest {

    private ReportsMetadataRepository metadataRepository;
    private ReportsConfigurationRepository configurationRepository;
    private ReportMetadataServiceImpl service;

    @BeforeEach
    void setUp() {
        metadataRepository = mock(ReportsMetadataRepository.class);
        configurationRepository = mock(ReportsConfigurationRepository.class);
        service = new ReportMetadataServiceImpl(metadataRepository, configurationRepository);
    }

    private static ReportSpec spec() {
        ReportSpec s = new ReportSpec();
        s.setReportCode("RC");
        s.setVersion(2);
        s.setOutputFileName("daily");
        s.setReportFormat(ReportFormatEnum.CSV);
        s.setReportFrequency(ReportFrequencyEnum.DAILY);
        s.setTemplateCode("T");
        s.setTemplateVersion(4);
        s.setVisibleToAll(false);
        s.setAllowedRoles(List.of("ADMIN"));
        return s;
    }

    // ------------------------------------------------------------------ creation

    @Test
    void schedulerRunsRecordTheSchedulerFrequencyAndName() {
        ReportsMetadata created = service.createMetadataRecord(spec(), "RIDES", "daily.csv", "SCHEDULER", null);

        assertThat(created.getProductName()).isEqualTo("RIDES");
        assertThat(created.getFileGeneratedDate()).isEqualTo(LocalDate.now().toString());
        assertThat(created.getSchedulerFrequency()).isEqualTo(ReportFrequencyEnum.DAILY);
        assertThat(created.getSchedulerName()).isEqualTo("DAILY_REPORT_CRON");
        assertThat(created.getReportCode()).isEqualTo("RC");
        assertThat(created.getRetryStatus()).isEqualTo(RetryStatus.NOT_ELIGIBLE);
        assertThat(created.getDataPeriodFrequency()).isEqualTo(ReportFrequencyEnum.DAILY);
        assertThat(created.getExecutionContext()).containsEntry("schedulerFrequency", ReportFrequencyEnum.DAILY)
                .containsEntry("dataPeriodFrequency", ReportFrequencyEnum.DAILY);
        assertThat(created.getDeliveryStatus()).isEqualTo(DeliveryStatus.IN_PROGRESS);
        assertThat(created.getAllowedRoles()).containsExactly("ADMIN");
        verify(metadataRepository).save(created);
    }

    @Test
    void manualRunsRecordTheManualFrequency() {
        ReportsMetadata created = service.createMetadataRecord(spec(), "RIDES", "daily.csv", "MANUAL", "m-1");

        assertThat(created.getManualFrequency()).isEqualTo(ReportFrequencyEnum.DAILY);
        assertThat(created.getMerchantId()).isEqualTo("m-1");
        assertThat(created.getExecutionContext()).containsEntry("manualFrequency", ReportFrequencyEnum.DAILY);
    }

    @Test
    void filteredOrCustomRangeRunsAreCustomAndHaveNoDataPeriod() {
        ReportSpec filtered = spec();
        filtered.setFiltersRequired(true);
        filtered.setFilters(List.of(new SearchFilterRequest()));
        ReportsMetadata byFilter = service.createMetadataRecord(filtered, "RIDES", "f.csv", "MANUAL", null);
        assertThat(byFilter.getCustomFrequency()).isEqualTo(ReportFrequencyEnum.DAILY);
        assertThat(byFilter.getDataPeriodFrequency()).isNull();
        assertThat(byFilter.getExecutionContext()).containsKey("filters").containsEntry("customFrequency",
                ReportFrequencyEnum.DAILY);

        ReportSpec ranged = spec();
        ranged.setCustomFromDate(LocalDate.of(2026, 1, 1));
        ranged.setCustomToDate(LocalDate.of(2026, 1, 2));
        ranged.setManualFromDate(LocalDate.of(2026, 2, 1));
        ranged.setManualToDate(LocalDate.of(2026, 2, 2));
        ReportsMetadata byRange = service.createMetadataRecord(ranged, "RIDES", "r.csv", "MANUAL", null);
        assertThat(byRange.getCustomFrequency()).isEqualTo(ReportFrequencyEnum.DAILY);
        assertThat(byRange.getDataPeriodFrequency()).isNull();
        assertThat(byRange.getExecutionContext()).containsEntry("customFromDate", LocalDate.of(2026, 1, 1))
                .containsEntry("manualToDate", LocalDate.of(2026, 2, 2));

        ReportSpec whole = spec();
        whole.setFetchEntireCollection(true);
        assertThat(service.createMetadataRecord(whole, "RIDES", "w.csv", "MANUAL", null).getDataPeriodFrequency()).isNull();
    }

    @Test
    void specsWithoutFrequencyOrVersionLeaveTheContextSparse() {
        ReportSpec bare = new ReportSpec();
        bare.setReportCode("RC");

        ReportsMetadata created = service.createMetadataRecord(bare, "RIDES", "x.csv", "MANUAL", null);

        assertThat(created.getExecutionContext()).hasSize(1);
        assertThat(created.getDataPeriodFrequency()).isNull();
    }

    @Test
    void scheduledDateRangesAreRecordedInTheContext() {
        ReportSpec scheduled = spec();
        com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig schedule =
                new com.railcab.reports.setup.reportsconfig.model.ReportScheduleConfig();
        schedule.setScheduledFromDate(LocalDate.of(2026, 3, 1));
        schedule.setScheduledToDate(LocalDate.of(2026, 3, 9));
        scheduled.setSchedules(List.of(schedule));

        ReportsMetadata created = service.createMetadataRecord(scheduled, "RIDES", "s.csv", "SCHEDULER", null);

        assertThat(created.getExecutionContext()).containsEntry("scheduledFromDate", LocalDate.of(2026, 3, 1))
                .containsEntry("scheduledToDate", LocalDate.of(2026, 3, 9));
    }

    @Test
    void creationFailuresAreRethrown() {
        doThrow(new IllegalStateException("db down")).when(metadataRepository).save(any());
        assertThatThrownBy(() -> service.createMetadataRecord(spec(), "RIDES", "x", "MANUAL", null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.createMetadataRecord(null, "RIDES", "x", "MANUAL", null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void schedulerNamesFollowTheFrequency() {
        assertThat(ReportMetadataServiceImpl.resolveSchedulerName(ReportFrequencyEnum.WEEKLY)).isEqualTo("WEEKLY_REPORT_CRON");
        assertThat(ReportMetadataServiceImpl.resolveSchedulerName(ReportFrequencyEnum.MONTHLY))
                .isEqualTo("MONTHLY_REPORT_CRON");
        assertThat(ReportMetadataServiceImpl.resolveSchedulerName(ReportFrequencyEnum.CUSTOM)).isNull();
    }

    // ------------------------------------------------------------------ persistence of the run

    @Test
    void persistExecutionKeepsAnExistingStartTime() {
        ReportsMetadata metadata = new ReportsMetadata();
        Instant started = Instant.now().minusSeconds(30);
        metadata.setExecutionStartTime(started);
        com.railcab.reports.execution.tracking.ReportExecutionTracker tracker = mock(
                com.railcab.reports.execution.tracking.ReportExecutionTracker.class);
        when(tracker.getSteps()).thenReturn(List.of());

        service.persistExecution(metadata, tracker, Instant.now());

        assertThat(metadata.getExecutionStartTime()).isEqualTo(started);
        assertThat(metadata.getTotalExecutionDurationMs()).isGreaterThanOrEqualTo(30_000L);
    }

    @Test
    void failAndReturnMarksTheRunFailedAndUpdatesTheConfiguredStatistics() {
        ReportsMetadata metadata = new ReportsMetadata();
        metadata.setFailureCode("NO_DATA");
        ReportSpec spec = spec();
        ReportsConfiguration config = new ReportsConfiguration();
        ReportSpec stored = spec();
        config.setReportSpecifications(List.of(stored));
        when(configurationRepository.findByProductNameAndOutputFileName("RIDES", "daily")).thenReturn(Optional.of(config));

        service.failAndReturn(metadata, spec, "RIDES", "no rows");

        assertThat(metadata.getProcessingStatus()).isEqualTo(ProcessingStatus.FAILED);
        assertThat(metadata.getFailureReason()).isEqualTo("no rows");
        assertThat(metadata.getFailureCode()).isEqualTo("NO_DATA");
        assertThat(metadata.getFileStatus()).isEqualTo(FileStatusEnum.FAILED);
        assertThat(metadata.getDeliveryStatus()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(metadata.getRetryable()).isFalse();
        assertThat(spec.getTotalRuns()).isEqualTo(1);
        assertThat(stored.getTotalRuns()).isEqualTo(1);
        verify(metadataRepository).update(metadata);
        verify(configurationRepository).update(config);
    }

    @Test
    void failAndReturnSwallowsPersistenceProblems() {
        doThrow(new IllegalStateException("db")).when(metadataRepository).update(any());

        service.failAndReturn(new ReportsMetadata(), spec(), "RIDES", "no rows");

        verify(configurationRepository, never()).update(any());
    }

    // ------------------------------------------------------------------ statistics

    @Test
    void successAndFailureCountersMaintainTheSuccessRate() {
        ReportSpec s = spec();

        service.markExecutionSuccess(s);
        service.markExecutionSuccess(s);
        service.markExecutionFailure(s);

        assertThat(s.getTotalRuns()).isEqualTo(3);
        assertThat(s.getSuccessCount()).isEqualTo(2);
        assertThat(s.getSuccessRate()).isCloseTo(66.666, org.assertj.core.data.Offset.offset(0.01));
        assertThat(s.getLastExecutedAt()).isNotNull();
    }

    @Test
    void savingStatisticsCopiesThemOntoTheMatchingConfiguredSpec() {
        ReportSpec updated = spec();
        updated.setTotalRuns(5);
        updated.setSuccessCount(4);
        updated.setSuccessRate(80.0);
        updated.setLastExecutedAt(Instant.now());
        ReportSpec other = new ReportSpec();
        other.setOutputFileName("other");
        ReportSpec match = spec();
        ReportsConfiguration config = new ReportsConfiguration();
        config.setReportSpecifications(List.of(other, match));
        when(configurationRepository.findByProductNameAndOutputFileName("RIDES", "daily")).thenReturn(Optional.of(config));

        service.saveUpdatedSpecToConfiguration(updated, "RIDES");

        assertThat(match.getTotalRuns()).isEqualTo(5);
        assertThat(match.getSuccessRate()).isEqualTo(80.0);
        assertThat(other.getTotalRuns()).isZero();
        verify(configurationRepository).update(config);
    }

    @Test
    void savingStatisticsDoesNothingWhenThereIsNothingToUpdate() {
        ReportSpec updated = spec();
        when(configurationRepository.findByProductNameAndOutputFileName("RIDES", "daily")).thenReturn(Optional.empty());
        service.saveUpdatedSpecToConfiguration(updated, "RIDES");

        ReportsConfiguration noSpecs = new ReportsConfiguration();
        when(configurationRepository.findByProductNameAndOutputFileName("RIDES", "daily")).thenReturn(Optional.of(noSpecs));
        service.saveUpdatedSpecToConfiguration(updated, "RIDES");
        noSpecs.setReportSpecifications(List.of());
        service.saveUpdatedSpecToConfiguration(updated, "RIDES");

        ReportSpec different = new ReportSpec();
        different.setOutputFileName("else");
        noSpecs.setReportSpecifications(List.of(different));
        service.saveUpdatedSpecToConfiguration(updated, "RIDES");

        doThrow(new IllegalStateException("db")).when(configurationRepository)
                .findByProductNameAndOutputFileName("RIDES", "boom");
        ReportSpec boom = spec();
        boom.setOutputFileName("boom");
        service.saveUpdatedSpecToConfiguration(boom, "RIDES");

        verify(configurationRepository, never()).update(any());
    }

    // ------------------------------------------------------------------ files and cancellation

    @Test
    void temporaryFilesAreDeletedQuietly(@TempDir Path dir) throws IOException {
        Path file = Files.createFile(dir.resolve("report.tmp"));

        service.deleteTempFileSafely(file);
        service.deleteTempFileSafely(file);
        service.deleteTempFileSafely(null);

        assertThat(file).doesNotExist();

        Path nonEmptyDir = Files.createDirectory(dir.resolve("full"));
        Files.createFile(nonEmptyDir.resolve("child"));
        service.deleteTempFileSafely(nonEmptyDir);
        assertThat(nonEmptyDir).exists();
    }

    @Test
    void cancellationIsRaisedOnlyWhenRequested() {
        ReportsMetadata metadata = new ReportsMetadata();
        service.checkCancellation(metadata);
        metadata.setCancellationRequested(false);
        service.checkCancellation(metadata);
        metadata.setCancellationRequested(true);

        assertThatThrownBy(() -> service.checkCancellation(metadata)).isInstanceOf(CancellationException.class);
    }
}
