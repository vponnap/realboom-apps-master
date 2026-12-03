package com.railcab.reports.generation.manual;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.MerchantSelectionType;
import com.railcab.reports.constants.EnumHelper.ReportExecutionMode;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.XlsxOverflowMode;
import com.railcab.reports.domain.events.ReportDomainEventPublisher;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.exceptions.BadRequestException;
import com.railcab.reports.execution.ReportAccessScopeService;
import com.railcab.reports.execution.command.ReportExecutionCommandRunner;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.execution.tracking.ReportExecutionTrackerBus;
import com.railcab.reports.generation.delivery.dto.DeliveryResult;
import com.railcab.reports.generation.dto.ReportExecutionResult;
import com.railcab.reports.generation.manual.dispatch.ManualReportDispatchService;
import com.railcab.reports.generation.manual.outcome.ManualExecutionOutcomeService;
import com.railcab.reports.generation.manual.preparation.ManualReportPreparationService;
import com.railcab.reports.generation.manual.queue.MerchantReportJobService;
import com.railcab.reports.generation.manual.queue.MerchantReportQueueResult;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.testsupport.TestAuth;
import com.railcab.reports.util.report.UnifiedDataIterator;

class ManualReportExecutionFlowTest {

    private ReportExecutionTrackerBus trackerBus;
    private ManualReportPreparationService preparation;
    private ManualExecutionOutcomeService outcome;
    private ManualReportDispatchService dispatch;
    private ReportDomainEventPublisher events;
    private ReportAccessScopeService access;
    private MerchantReportJobService merchantJobs;
    private ManualReportExecutionService service;

    private ReportExecutionTracker tracker;
    private SystemConfiguration system;
    private ReportSpec loaded;
    private UnifiedDataIterator data;
    private ReportsMetadata created;
    private ResponseEntity<Object> streamed;

    @BeforeEach
    void setUp() throws Exception {
        trackerBus = mock(ReportExecutionTrackerBus.class);
        preparation = mock(ManualReportPreparationService.class);
        outcome = mock(ManualExecutionOutcomeService.class);
        dispatch = mock(ManualReportDispatchService.class);
        events = mock(ReportDomainEventPublisher.class);
        access = mock(ReportAccessScopeService.class);
        merchantJobs = mock(MerchantReportJobService.class);
        service = new ManualReportExecutionService(trackerBus, new ObjectMapper().registerModule(new JavaTimeModule()),
                preparation, outcome, dispatch, events, new ReportExecutionCommandRunner(), access, merchantJobs);
        TestAuth.login("tester", "org-a");

        tracker = new ReportExecutionTracker("t-1", "RIDES", "manual");
        when(trackerBus.createTracker(anyString(), any())).thenReturn(tracker);
        loaded = new ReportSpec();
        loaded.setOutputFileName("daily");
        loaded.setReportCode("RC");
        loaded.setReportFormat(ReportFormatEnum.CSV);
        loaded.setReportFrequency(ReportFrequencyEnum.DAILY);
        system = new SystemConfiguration();
        system.setProductName("RIDES");
        data = mock(UnifiedDataIterator.class);
        created = new ReportsMetadata();
        created.setId("meta-1");
        streamed = ResponseEntity.ok("stream");

        when(access.canAccess(any(ReportSpec.class))).thenReturn(true);
        when(preparation.loadReportSpec(anyString(), anyString(), any())).thenReturn(loaded);
        when(preparation.loadSystemConfig(anyString(), any(), any(), any(), any())).thenReturn(system);
        when(preparation.retrieveRowCountIfRequired(any(), any(), any())).thenReturn(
                CommonResponseObject.buildResponse(true, "ok", Map.of("found", 10L, "allowed", 100L), 200, Instant.now()));
        when(preparation.fetchReportData(any(), any(), any(), any(), any(), any())).thenReturn(data);
        when(dispatch.buildReportFileName(any(), anyString())).thenReturn("daily.csv");
        when(outcome.createMetadata(any(), anyString(), anyString(), anyString(), any(), any())).thenReturn(created);
        when(outcome.createMetadata(any(), anyString(), anyString(), anyString(), any(), any(), any(), any(), any()))
                .thenReturn(created);
        ReportExecutionResult generated = new ReportExecutionResult();
        generated.setFilePath("s3://daily.csv");
        generated.setTotalRecords(10);
        generated.setFileSize(100);
        when(dispatch.generateReportFile(any(), any(), any(), anyString(), any(), anyString())).thenReturn(generated);
        DeliveryResult delivered = new DeliveryResult();
        delivered.setFilePath("s3://daily.csv");
        delivered.setFileSize(100);
        delivered.setDeliveryStatus(DeliveryStatus.SENT);
        when(dispatch.dispatchReport(anyString(), anyString(), anyString(), any(), any(), any())).thenReturn(delivered);
        doReturn(streamed).when(dispatch).streamResponse(any(), anyString(), any());
        doReturn(ResponseEntity.badRequest().body("failed")).when(outcome).handleGlobalFailure(any(), any(), any(), any(),
                any());
    }

    @AfterEach
    void tearDown() {
        TestAuth.clear();
    }

    private static CommonRequestObject request(Map<String, Object> payload) {
        CommonRequestObject req = new CommonRequestObject();
        req.setProductName("RIDES");
        req.setRequestObject(payload);
        return req;
    }

    private Exception failureOf(ResponseEntity<?> response) {
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        ArgumentCaptor<Exception> captor = ArgumentCaptor.forClass(Exception.class);
        verify(outcome).handleGlobalFailure(any(), any(), any(), any(), captor.capture());
        return captor.getValue();
    }

    // ------------------------------------------------------------------ trigger

    @Test
    void aPlainRequestRunsTheWholePipelineAndStreamsTheResult() {
        ResponseEntity<?> response = service.triggerReport(request(Map.of("outputFileName", "daily")));

        assertThat(response).isSameAs(streamed);
        assertThat(created.getTotalRecordsProcessed()).isEqualTo(10);
        assertThat(created.getDeliveryStatus()).isEqualTo(DeliveryStatus.SENT);
        assertThat(created.getFileSizeBytes()).isEqualTo(100);
        verify(outcome).finalizeExecution(eq(created), any(), any(), any());
        verify(events).publishUserNotification(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void requestFiltersFormatsAndDateRangesAreAppliedToTheLoadedSpec() {
        Map<String, Object> payload = Map.of("outputFileName", "daily", "reportFormats", List.of("PDF"),
                "filters", List.of(Map.of("fieldName", "status", "fieldValue", "OK", "fieldType", "STRING")),
                "manualFromDate", "2026-01-01", "manualToDate", "2026-01-31");
        loaded.setCustomFrequency(ReportFrequencyEnum.WEEKLY);
        loaded.setManualFrequency(ReportFrequencyEnum.MONTHLY);

        service.triggerReport(request(payload));

        assertThat(loaded.getReportFormat()).isEqualTo(ReportFormatEnum.PDF);
        assertThat(loaded.isFiltersRequired()).isTrue();
        assertThat(loaded.getFilters()).hasSize(1);
        assertThat(loaded.getManualFromDate()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(loaded.getReportFrequency()).isEqualTo(ReportFrequencyEnum.WEEKLY);
    }

    @Test
    void aCustomDateRangeSelectsTheCustomModeAndFrequency() {
        loaded.setCustomFrequency(ReportFrequencyEnum.MONTHLY);

        service.triggerReport(request(Map.of("outputFileName", "daily", "customFromDate", "2026-02-01",
                "customToDate", "2026-02-10")));

        assertThat(loaded.getCustomFromDate()).isEqualTo(LocalDate.of(2026, 2, 1));
        assertThat(loaded.getReportFrequency()).isEqualTo(ReportFrequencyEnum.MONTHLY);
        assertThat(loaded.getManualFromDate()).isNull();
    }

    @Test
    void manualRunsPreferTheManualFrequencyAndFallBackToTheReportFrequency() {
        loaded.setManualFrequency(ReportFrequencyEnum.WEEKLY);
        service.triggerReport(request(Map.of("outputFileName", "daily")));
        assertThat(loaded.getReportFrequency()).isEqualTo(ReportFrequencyEnum.WEEKLY);

        loaded.setManualFrequency(null);
        loaded.setReportFrequency(ReportFrequencyEnum.MONTHLY);
        service.triggerReport(request(Map.of("outputFileName", "daily")));
        assertThat(loaded.getReportFrequency()).isEqualTo(ReportFrequencyEnum.MONTHLY);
    }

    @Test
    void invalidRequestsAreHandedToTheGlobalFailureHandler() {
        Exception badRange = null;
        ResponseEntity<?> response = service.triggerReport(request(Map.of("outputFileName", "daily", "manualFromDate",
                "2026-03-01", "manualToDate", "2026-02-01")));
        badRange = failureOf(response);
        assertThat(badRange).isInstanceOf(BadRequestException.class);
        verify(preparation, never()).validateRequest(any(), any());
    }

    @Test
    void reportsTheUserMayNotAccessOrModesTheyDoNotSupportFail() {
        when(access.canAccess(any(ReportSpec.class))).thenReturn(false);
        Exception denied = failureOf(service.triggerReport(request(Map.of("outputFileName", "daily"))));
        assertThat(denied).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
    }

    @Test
    void reportsThatDoNotSupportTheRequestedModeAreRejected() {
        loaded.setSupportedExecutionModes(List.of(ReportExecutionMode.SCHEDULER));

        Exception unsupported = failureOf(service.triggerReport(request(Map.of("outputFileName", "daily"))));

        assertThat(unsupported).isInstanceOf(BadRequestException.class);
    }

    @Test
    void writesNeedASignedInUser() {
        TestAuth.clear();
        assertThatThrownBy(() -> service.triggerReport(request(Map.of("outputFileName", "daily"))))
                .isInstanceOf(IllegalStateException.class);
    }

    // ------------------------------------------------------------------ merchants

    @Test
    void merchantSpecificRequestsAreQueuedForAllOrSelectedMerchants() {
        when(merchantJobs.enqueueAllMerchants(any(), any(), eq("tester")))
                .thenReturn(new MerchantReportQueueResult("b1", 5, 5, "QUEUED"));
        when(merchantJobs.enqueueSelectedMerchants(any(), any(), any(), eq("tester")))
                .thenReturn(new MerchantReportQueueResult("b2", 1, 1, "QUEUED"));
        loaded.setMerchantSelectionType(MerchantSelectionType.ALL);

        ResponseEntity<?> all = service.triggerReport(request(Map.of("outputFileName", "daily", "merchantSpecific", true)));
        assertThat(all.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);
        assertThat((Map<String, Object>) ((CommonResponseObject) all.getBody()).getResponseObject())
                .containsEntry("batchId", "b1");

        loaded.setMerchantSelectionType(MerchantSelectionType.SPECIFIC);
        loaded.setMerchantIds(List.of("m1"));
        ResponseEntity<?> selected = service
                .triggerReport(request(Map.of("outputFileName", "daily", "merchantSpecific", true)));
        assertThat((Map<String, Object>) ((CommonResponseObject) selected.getBody()).getResponseObject())
                .containsEntry("batchId", "b2");

        loaded.setMerchantIds(null);
        service.triggerReport(request(Map.of("outputFileName", "daily", "merchantSpecific", true)));
        verify(merchantJobs).enqueueSelectedMerchants(any(), any(), eq(List.of()), eq("tester"));
    }

    @Test
    void aMerchantJobRunsThePipelineForOneMerchant() {
        ReportSpec jobSpec = new ReportSpec();
        jobSpec.setOutputFileName("daily");
        jobSpec.setReportFormat(ReportFormatEnum.CSV);
        when(outcome.createMetadata(any(), anyString(), anyString(), anyString(), any(), any(), any(), any(), any()))
                .thenReturn(created);

        service.executeMerchantReportJob(request(Map.of()), jobSpec, "tester", "m1", "batch-1", Instant.now(),
                Instant.now(), 2);

        verify(preparation).fetchReportData(any(ReportSpec.class), any(), any(), any(), eq("m1"), any());
        verify(outcome).createMetadata(any(), eq("RIDES"), anyString(), eq("tester"), any(), eq("m1"), any(), any(),
                eq(2));
    }

    @Test
    void merchantJobsWithoutQueueInformationUseTheSimpleMetadataFactory() {
        ReportSpec jobSpec = new ReportSpec();
        jobSpec.setOutputFileName("daily");
        jobSpec.setReportFormat(ReportFormatEnum.CSV);

        service.executeMerchantReportJob(request(Map.of()), jobSpec, "tester", "m1", "batch-1", null, null, null);

        verify(outcome).createMetadata(any(), eq("RIDES"), anyString(), eq("tester"), any(), eq("m1"));
    }

    @Test
    void merchantJobFailuresAreReportedAndRethrown() throws Exception {
        ReportSpec jobSpec = new ReportSpec();
        jobSpec.setOutputFileName("daily");
        jobSpec.setReportFormat(ReportFormatEnum.CSV);
        when(preparation.loadSystemConfig(anyString(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("config down"));

        assertThatThrownBy(() -> service.executeMerchantReportJob(request(Map.of()), jobSpec, "tester", "m1", "b", null,
                null, null)).isInstanceOf(IllegalStateException.class);

        verify(outcome).handleGlobalFailure(any(), any(), any(), any(), any(IllegalStateException.class));
    }

    // ------------------------------------------------------------------ formats, fallback, chunks

    @Test
    void severalFormatsProduceOneResultPerFormat() {
        loaded.setReportFormats(List.of(ReportFormatEnum.CSV, ReportFormatEnum.PDF));

        ResponseEntity<?> response = service.triggerReport(request(Map.of("outputFileName", "daily")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = (Map<String, Object>) ((CommonResponseObject) response.getBody()).getResponseObject();
        assertThat(body).containsEntry("totalFormats", 2);
        verify(dispatch, times(2)).generateReportFile(any(), any(), any(), anyString(), any(), anyString());
    }

    @Test
    void anExceededPdfLimitSwitchesTheRunToCsvAndRecordsWhy() {
        loaded.setReportFormat(ReportFormatEnum.PDF);
        when(preparation.retrieveRowCountIfRequired(any(), any(), any())).thenReturn(CommonResponseObject.buildResponse(
                true, "ok", Map.of("found", 500L, "allowed", 100L), 200, Instant.now()));

        service.triggerReport(request(Map.of("outputFileName", "daily")));

        assertThat(loaded.getReportFormat()).isEqualTo(ReportFormatEnum.CSV);
        assertThat(created.getExecutionContext()).containsEntry("formatFallbackApplied", true)
                .containsEntry("requestedReportFormat", "PDF");
    }

    @Test
    void withinLimitsOrWithoutAnAllowedCountTheRequestedFormatIsKept() {
        loaded.setReportFormat(ReportFormatEnum.PDF);
        service.triggerReport(request(Map.of("outputFileName", "daily")));
        assertThat(loaded.getReportFormat()).isEqualTo(ReportFormatEnum.PDF);

        loaded.setReportFormat(ReportFormatEnum.XLSX);
        loaded.setXlsxOverflowMode(XlsxOverflowMode.MULTIPLE_SHEETS);
        when(preparation.retrieveRowCountIfRequired(any(), any(), any())).thenReturn(CommonResponseObject.buildResponse(
                true, "ok", Map.of("found", 5L), 200, Instant.now()));
        service.triggerReport(request(Map.of("outputFileName", "daily")));
        assertThat(loaded.getReportFormat()).isEqualTo(ReportFormatEnum.XLSX);
        verify(preparation, times(2)).validateRowCountIfRequired(any(), any(), any());
    }

    @Test
    void xlsxOverflowIsSplitIntoChunkFiles() throws Exception {
        loaded.setReportFormat(ReportFormatEnum.XLSX);
        loaded.setXlsxOverflowMode(XlsxOverflowMode.MULTIPLE_FILES);
        loaded.setXlsxRowsPerFileLimit(10L);
        when(preparation.retrieveRowCountIfRequired(any(), any(), any())).thenReturn(CommonResponseObject.buildResponse(
                true, "ok", Map.of("found", 25L), 200, Instant.now()));
        ReportExecutionResult chunk = new ReportExecutionResult();
        chunk.setFilePath("s3://chunk.xlsx");
        chunk.setTotalRecords(10);
        chunk.setChunkDataStartDate("2026-01-01");
        chunk.setChunkDataEndDate("2026-01-02");
        when(dispatch.generateReportFileChunk(any(), any(), any(), anyString(), any(), anyString(), anyLong(), anyBoolean()))
                .thenReturn(chunk);
        when(dispatch.buildReportFileName(any(), anyString())).thenReturn("daily.xlsx");

        ResponseEntity<?> response = service.triggerReport(request(Map.of("outputFileName", "daily")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = (Map<String, Object>) ((CommonResponseObject) response.getBody()).getResponseObject();
        assertThat(body).containsEntry("totalFiles", 3).containsEntry("totalRecords", 25L);
        verify(dispatch, times(3)).generateReportFileChunk(any(), any(), any(), anyString(), any(), anyString(), eq(10L),
                anyBoolean());
        verify(data, never()).close();
    }

    @Test
    void aFailingChunkStillClosesTheDataSource() throws Exception {
        loaded.setReportFormat(ReportFormatEnum.XLSX);
        loaded.setXlsxOverflowMode(XlsxOverflowMode.MULTIPLE_FILES);
        loaded.setXlsxRowsPerFileLimit(10L);
        when(preparation.retrieveRowCountIfRequired(any(), any(), any())).thenReturn(CommonResponseObject.buildResponse(
                true, "ok", Map.of("found", 25L), 200, Instant.now()));
        when(dispatch.generateReportFileChunk(any(), any(), any(), anyString(), any(), anyString(), anyLong(), anyBoolean()))
                .thenThrow(new IllegalStateException("chunk failed"));

        service.triggerReport(request(Map.of("outputFileName", "daily")));

        verify(data).close();
        verify(outcome).handleGlobalFailure(any(), any(), any(), any(), any(IllegalStateException.class));
    }
}
