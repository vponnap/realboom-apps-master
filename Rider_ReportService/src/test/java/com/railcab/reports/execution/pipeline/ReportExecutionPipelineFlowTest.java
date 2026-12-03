package com.railcab.reports.execution.pipeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.XlsxOverflowMode;
import com.railcab.reports.domain.events.ReportDomainEventPublisher;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.execution.failure.ReportFailureMapping;
import com.railcab.reports.execution.failure.ReportFailureResolutionChain;
import com.railcab.reports.execution.queue.ReportLockService;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.data.ReportDataService;
import com.railcab.reports.generation.delivery.ReportDeliveryService;
import com.railcab.reports.generation.delivery.dto.DeliveryResult;
import com.railcab.reports.generation.dto.ReportExecutionResult;
import com.railcab.reports.generation.metadata.ReportMetadataService;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.generation.writer.ReportFileGenerator;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.util.report.ReportCronEvaluator;
import com.railcab.reports.util.report.ReportFileNameBuilder;
import com.railcab.reports.util.report.UnifiedDataIterator;

class ReportExecutionPipelineFlowTest {

    private static final String PRODUCT = "RIDES";

    private ReportExecutionLimiter limiter;
    private ReportConfigService configService;
    private ReportDataService dataService;
    private ReportFileGenerator fileGenerator;
    private ReportDeliveryService deliveryService;
    private ReportMetadataService metadataService;
    private ReportFileNameBuilder fileNameBuilder;
    private ReportCronEvaluator cronEvaluator;
    private ReportDomainEventPublisher events;
    private ReportFailureResolutionChain failureChain;
    private ReportExecutionPipeline pipeline;

    private ReportsConfiguration config;
    private SystemConfiguration system;
    private ReportSpec spec;
    private ReportsMetadata metadata;
    private UnifiedDataIterator data;

    @BeforeEach
    void setUp() throws Exception {
        limiter = mock(ReportExecutionLimiter.class);
        configService = mock(ReportConfigService.class);
        dataService = mock(ReportDataService.class);
        fileGenerator = mock(ReportFileGenerator.class);
        deliveryService = mock(ReportDeliveryService.class);
        metadataService = mock(ReportMetadataService.class);
        fileNameBuilder = mock(ReportFileNameBuilder.class);
        cronEvaluator = mock(ReportCronEvaluator.class);
        events = mock(ReportDomainEventPublisher.class);
        failureChain = mock(ReportFailureResolutionChain.class);
        Executor direct = Runnable::run;
        pipeline = new ReportExecutionPipeline(limiter, mock(ReportLockService.class), configService, dataService,
                fileGenerator, deliveryService, metadataService, fileNameBuilder, cronEvaluator, direct, direct, direct,
                events, failureChain);

        config = new ReportsConfiguration();
        config.setProductName(PRODUCT);
        config.setCreatedBy("owner-1");
        system = new SystemConfiguration();
        system.setProductName(PRODUCT);
        system.setActive(true);
        spec = new ReportSpec();
        spec.setOutputFileName("daily");
        spec.setReportCode("RC");
        spec.setVersion(1);
        spec.setActive(true);
        spec.setReportFormat(ReportFormatEnum.CSV);
        metadata = new ReportsMetadata();
        data = mock(UnifiedDataIterator.class);
        when(data.hasData()).thenReturn(true);

        when(configService.fetchSystemConfig(PRODUCT)).thenReturn(system);
        when(fileNameBuilder.buildReportFileName(any(ReportSpec.class), eq(PRODUCT))).thenAnswer(
                i -> "daily." + ((ReportSpec) i.getArgument(0)).getReportFormat().name().toLowerCase());
        when(limiter.tryAcquire(PRODUCT, "RC")).thenReturn(true);
        when(limiter.availableGlobalPermits()).thenReturn(7);
        when(cronEvaluator.shouldExecute(any(), any(), any())).thenReturn(true);
        when(dataService.fetchReportData(any(), any(), any())).thenReturn(data);
        ReportExecutionResult generated = new ReportExecutionResult();
        generated.setFilePath("/tmp/daily.csv");
        generated.setFileSize(123);
        generated.setTotalRecords(10);
        generated.setTps(5.5);
        when(fileGenerator.generateReportSync(any(), any(), any(), anyString(), any(), anyString())).thenReturn(generated);
        DeliveryResult delivered = new DeliveryResult();
        delivered.setFileSize(120);
        delivered.setDeliveryStatus(DeliveryStatus.SENT);
        when(deliveryService.sendToCommunicationChannelSync(anyString(), anyString(), anyString(), any(), any(), any()))
                .thenReturn(delivered);
        when(failureChain.resolve(any(), anyString(), anyString())).thenReturn(new ReportFailureMapping("failed", "FAIL_CODE", false));
    }

    private void run(boolean skipCron, ReportsMetadata meta) {
        pipeline.executeReport(config, spec, PRODUCT, LocalDateTime.of(2026, 3, 2, 7, 30), skipCron, meta);
    }

    @Test
    void aSuccessfulRunGeneratesDeliversAndNotifiesTheOwner() {
        run(true, metadata);

        assertThat(metadata.getProcessingStatus()).isEqualTo(ProcessingStatus.SUCCESS);
        assertThat(metadata.getFileName()).isEqualTo("daily.csv");
        assertThat(metadata.getTotalRecordsProcessed()).isEqualTo(10);
        assertThat(metadata.getSemaphorePermitsAtStart()).isEqualTo(7);
        verify(deliveryService).applyDeliveryResult(eq(metadata), any(DeliveryResult.class));
        verify(metadataService).markExecutionSuccess(spec);
        verify(metadataService).saveUpdatedSpecToConfiguration(spec, PRODUCT);
        verify(events).publishUserNotification(eq("owner-1"), anyString(), anyString(), anyString(), anyString());
        verify(limiter).release(PRODUCT, "RC");
    }

    @Test
    void metadataIsCreatedWhenNoneWasSupplied() {
        ReportsMetadata created = new ReportsMetadata();
        when(metadataService.createMetadataRecord(any(), eq(PRODUCT), anyString(), anyString(), any())).thenReturn(created);
        config.setCreatedBy(null);

        run(true, null);

        assertThat(created.getProcessingStatus()).isEqualTo(ProcessingStatus.SUCCESS);
        verify(events, never()).publishUserNotification(any(), any(), any(), any(), any());
    }

    @Test
    void everyRequestedFormatIsExecutedSeparately() throws Exception {
        spec.setReportFormats(List.of(ReportFormatEnum.CSV, ReportFormatEnum.PDF));
        ReportsMetadata second = new ReportsMetadata();
        when(metadataService.createMetadataRecord(any(), eq(PRODUCT), anyString(), anyString(), any())).thenReturn(second);
        when(dataService.retrieveRowCount(any(), any(), any()))
                .thenReturn(CommonResponseObject.buildResponse(true, "ok", Map.of("found", 3L), 200, Instant.now()));

        run(true, metadata);

        verify(fileGenerator, times(2)).generateReportSync(any(), any(), any(), anyString(), any(), anyString());
        assertThat(metadata.getReportFormat()).isEqualTo(ReportFormatEnum.CSV);
        assertThat(second.getReportFormat()).isEqualTo(ReportFormatEnum.PDF);
    }

    @Test
    void inactiveSpecsAndCronMissesAreCancelled() throws Exception {
        spec.setActive(false);
        run(false, metadata);
        assertThat(metadata.getProcessingStatus()).isEqualTo(ProcessingStatus.CANCELLED);

        spec.setActive(true);
        ReportsMetadata other = new ReportsMetadata();
        when(cronEvaluator.shouldExecute(any(), any(), any())).thenReturn(false);
        run(false, other);
        assertThat(other.getProcessingStatus()).isEqualTo(ProcessingStatus.CANCELLED);

        run(false, null);
        verify(fileGenerator, never()).generateReportSync(any(), any(), any(), anyString(), any(), anyString());
    }

    @Test
    void aMissingOrInactiveSystemConfigurationFailsTheRunAndNotifies() throws Exception {
        when(configService.fetchSystemConfig(PRODUCT)).thenReturn(null);
        run(true, metadata);
        assertThat(metadata.getProcessingStatus()).isEqualTo(ProcessingStatus.FAILED);
        verify(deliveryService).sendFailureNotification(eq(PRODUCT), anyString(), anyString(), anyString(), eq(spec), any());

        system.setActive(false);
        when(configService.fetchSystemConfig(PRODUCT)).thenReturn(system);
        doThrow(new jakarta.mail.MessagingException("smtp")).when(deliveryService)
                .sendFailureNotification(anyString(), anyString(), anyString(), anyString(), any(), any());
        ReportsMetadata other = new ReportsMetadata();
        run(true, other);
        assertThat(other.getProcessingStatus()).isEqualTo(ProcessingStatus.FAILED);
    }

    @Test
    void whenNoPermitIsAvailableTheRunFailsAsBusy() throws Exception {
        when(limiter.tryAcquire(PRODUCT, "RC")).thenReturn(false);
        run(true, metadata);
        assertThat(metadata.getFailureCode()).isNotNull();
        verify(limiter, never()).release(anyString(), anyString());

        when(limiter.tryAcquire(PRODUCT, "RC")).thenThrow(new InterruptedException("stop"));
        ReportsMetadata other = new ReportsMetadata();
        run(true, other);
        assertThat(other.getProcessingStatus()).isEqualTo(ProcessingStatus.FAILED);
        assertThat(Thread.interrupted()).isTrue();
    }

    @Test
    void xlsxAndPdfRunsAreSwitchedToCsvWhenTheRowLimitIsExceeded() {
        spec.setReportFormat(ReportFormatEnum.PDF);
        when(dataService.retrieveRowCount(any(), any(), any())).thenReturn(CommonResponseObject.buildResponse(true, "ok",
                Map.of("found", 100L, "allowed", 10L), 200, Instant.now()));

        run(true, metadata);

        assertThat(spec.getReportFormat()).isEqualTo(ReportFormatEnum.CSV);
        assertThat(metadata.getReportFormat()).isEqualTo(ReportFormatEnum.CSV);
        assertThat(metadata.getExecutionContext()).containsEntry("formatFallbackApplied", true)
                .containsEntry("requestedReportFormat", "PDF").containsEntry("actualReportFormat", "CSV");
        assertThat(metadata.getFileName()).isEqualTo("daily.csv");
    }

    @Test
    void withinTheLimitOrWithoutAnAllowedCountNoFallbackHappens() {
        spec.setReportFormat(ReportFormatEnum.PDF);
        when(dataService.retrieveRowCount(any(), any(), any())).thenReturn(CommonResponseObject.buildResponse(true, "ok",
                Map.of("found", 5L, "allowed", 10L), 200, Instant.now()));
        run(true, metadata);
        assertThat(spec.getReportFormat()).isEqualTo(ReportFormatEnum.PDF);

        when(dataService.retrieveRowCount(any(), any(), any())).thenReturn(null);
        run(true, new ReportsMetadata());
        assertThat(spec.getReportFormat()).isEqualTo(ReportFormatEnum.PDF);

        spec.setReportFormat(ReportFormatEnum.XLSX);
        system.setXlsxOverflowMode(List.of(XlsxOverflowMode.MULTIPLE_SHEETS));
        when(dataService.retrieveRowCount(any(), any(), any())).thenReturn(CommonResponseObject.buildResponse(true, "ok",
                Map.of("found", 100L, "allowed", 10L), 200, Instant.now()));
        run(true, new ReportsMetadata());
        assertThat(spec.getReportFormat()).isEqualTo(ReportFormatEnum.XLSX);

        spec.setRelationalJoin(true);
        run(true, new ReportsMetadata());
        verify(dataService, times(3)).retrieveRowCount(any(), any(), any());
    }

    @Test
    void xlsxOverflowIsSplitIntoChunkFiles() throws Exception {
        spec.setReportFormat(ReportFormatEnum.XLSX);
        spec.setXlsxRowsPerFileLimit(10L);
        spec.setXlsxOverflowMode(XlsxOverflowMode.MULTIPLE_FILES);
        when(dataService.retrieveRowCount(any(), any(), any())).thenReturn(CommonResponseObject.buildResponse(true, "ok",
                Map.of("found", 25L), 200, Instant.now()));
        ReportExecutionResult chunk = new ReportExecutionResult();
        chunk.setFilePath("/tmp/chunk.xlsx");
        chunk.setFileSize(50);
        chunk.setTotalRecords(10);
        chunk.setChunkDataStartDate("2026-01-01");
        chunk.setChunkDataEndDate("2026-01-02");
        when(fileGenerator.generateReportChunkSync(any(), any(), any(), anyString(), any(), anyString(), anyLong(),
                anyBoolean())).thenReturn(chunk);
        when(metadataService.createMetadataRecord(any(), eq(PRODUCT), anyString(), anyString(), any()))
                .thenAnswer(i -> new ReportsMetadata());

        run(true, metadata);

        verify(fileGenerator, times(3)).generateReportChunkSync(any(), any(), any(), anyString(), any(), anyString(),
                eq(10L), anyBoolean());
        verify(deliveryService, times(3)).sendToCommunicationChannelSync(anyString(), anyString(), anyString(), any(),
                any(), any());
        verify(metadataService).markExecutionSuccess(spec);
        verify(events).publishUserNotification(eq("owner-1"), anyString(), anyString(), anyString(), anyString());
        verify(data, never()).close();
    }

    @Test
    void chunkedGenerationWithoutDataStopsEarly() throws Exception {
        spec.setReportFormat(ReportFormatEnum.XLSX);
        spec.setXlsxRowsPerFileLimit(10L);
        spec.setXlsxOverflowMode(XlsxOverflowMode.MULTIPLE_FILES);
        when(dataService.retrieveRowCount(any(), any(), any())).thenReturn(CommonResponseObject.buildResponse(true, "ok",
                Map.of("found", 25L), 200, Instant.now()));
        when(data.hasData()).thenReturn(false);

        run(true, metadata);

        verify(metadataService).failAndReturn(eq(metadata), eq(spec), eq(PRODUCT), anyString());
        verify(fileGenerator, never()).generateReportChunkSync(any(), any(), any(), anyString(), any(), anyString(),
                anyLong(), anyBoolean());
    }

    @Test
    void anUnreachableDataSourceFailsRetryably() {
        when(dataService.fetchReportData(any(), any(), any())).thenThrow(new IllegalStateException("down"));

        run(true, metadata);

        assertThat(metadata.getProcessingStatus()).isEqualTo(ProcessingStatus.FAILED);
        assertThat(metadata.getRetryable()).isTrue();
        verify(metadataService, never()).markExecutionFailure(any());
    }

    @Test
    void anEmptyResultSetIsReportedAsNoData() throws Exception {
        when(data.hasData()).thenReturn(false);
        run(true, metadata);
        verify(metadataService).failAndReturn(eq(metadata), eq(spec), eq(PRODUCT), anyString());
        verify(metadataService).persistExecution(eq(metadata), any(ReportExecutionTracker.class), any(Instant.class));

        when(dataService.fetchReportData(any(), any(), any())).thenReturn(null);
        doThrow(new jakarta.mail.MessagingException("x")).when(deliveryService)
                .sendFailureNotification(anyString(), anyString(), anyString(), anyString(), any(), any());
        run(true, new ReportsMetadata());
        verify(fileGenerator, never()).generateReportSync(any(), any(), any(), anyString(), any(), anyString());
    }

    @Test
    void generationFailuresMarkTheSpecOnlyWhenTheyAreNotRetryable() throws Exception {
        when(fileGenerator.generateReportSync(any(), any(), any(), anyString(), any(), anyString()))
                .thenThrow(new IllegalStateException("boom"));

        run(true, metadata);

        assertThat(metadata.getFailureCode()).isEqualTo("FAIL_CODE");
        assertThat(metadata.getRetryable()).isFalse();
        verify(metadataService).markExecutionFailure(spec);

        when(failureChain.resolve(any(), anyString(), anyString())).thenReturn(new ReportFailureMapping("again", "RETRY", true));
        ReportsMetadata retryable = new ReportsMetadata();
        run(true, retryable);
        assertThat(retryable.getRetryable()).isTrue();
        verify(metadataService, times(1)).markExecutionFailure(spec);
    }

    @Test
    void deliveryFailuresAreMappedLikeGenerationFailures() {
        when(deliveryService.sendToCommunicationChannelSync(anyString(), anyString(), anyString(), any(), any(), any()))
                .thenThrow(new IllegalStateException("smtp down"));

        run(true, metadata);

        assertThat(metadata.getProcessingStatus()).isEqualTo(ProcessingStatus.FAILED);
        verify(metadataService).markExecutionFailure(spec);

        when(failureChain.resolve(any(), anyString(), anyString())).thenReturn(new ReportFailureMapping("x", "Y", true));
        run(true, new ReportsMetadata());
        verify(metadataService, times(1)).markExecutionFailure(spec);
    }

    @Test
    void unexpectedErrorsAreCaughtMappedAndReportedToTheOwner() {
        doThrow(new IllegalStateException("cancel check blew up")).when(metadataService).checkCancellation(any());

        run(true, metadata);

        assertThat(metadata.getProcessingStatus()).isEqualTo(ProcessingStatus.FAILED);
        verify(events).publishUserNotification(eq("owner-1"), eq("Scheduled Report Failed"), anyString(), anyString(),
                anyString());
        verify(limiter).release(PRODUCT, "RC");

        config.setCreatedBy(null);
        when(failureChain.resolve(any(), anyString(), anyString())).thenReturn(new ReportFailureMapping("x", "Y", true));
        run(true, new ReportsMetadata());
        verify(events, times(1)).publishUserNotification(any(), any(), any(), any(), any());
    }

    @Test
    void executionStatisticsAreCapturedInTheFailureTracker() {
        ArgumentCaptor<ReportExecutionTracker> tracker = ArgumentCaptor.forClass(ReportExecutionTracker.class);
        run(true, metadata);
        verify(metadataService).persistExecution(eq(metadata), tracker.capture(), any(Instant.class));
        assertThat(tracker.getValue()).isNotNull();
    }
}
