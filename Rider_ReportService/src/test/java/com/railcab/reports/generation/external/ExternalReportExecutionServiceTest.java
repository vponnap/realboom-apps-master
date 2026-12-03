package com.railcab.reports.generation.external;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import com.railcab.reports.constants.EnumHelper.DeliveryStatus;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.domain.events.ReportDomainEventPublisher;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.execution.command.ReportExecutionCommandRunner;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.execution.tracking.ReportExecutionTrackerBus;
import com.railcab.reports.generation.delivery.dto.DeliveryResult;
import com.railcab.reports.generation.dto.ReportExecutionResult;
import com.railcab.reports.generation.manual.dispatch.ManualReportDispatchService;
import com.railcab.reports.generation.manual.outcome.ManualExecutionOutcomeService;
import com.railcab.reports.generation.manual.preparation.ManualReportPreparationService;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.testsupport.TestAuth;
import com.railcab.reports.util.report.UnifiedDataIterator;

class ExternalReportExecutionServiceTest {

    private ManualReportPreparationService preparation;
    private ManualExecutionOutcomeService outcome;
    private ManualReportDispatchService dispatch;
    private ReportDomainEventPublisher events;
    private ExternalReportExecutionService service;
    private ReportSpec spec;
    private ReportsMetadata created;
    private ResponseEntity<Object> streamed;
    private DeliveryResult delivered;
    private ReportExecutionResult generated;

    @BeforeEach
    void setUp() throws Exception {
        ReportExecutionTrackerBus trackerBus = mock(ReportExecutionTrackerBus.class);
        preparation = mock(ManualReportPreparationService.class);
        outcome = mock(ManualExecutionOutcomeService.class);
        dispatch = mock(ManualReportDispatchService.class);
        events = mock(ReportDomainEventPublisher.class);
        service = new ExternalReportExecutionService(trackerBus, preparation, outcome, dispatch, events,
                new ReportExecutionCommandRunner());
        TestAuth.login("api-user", "org-a");
        when(trackerBus.createTracker(anyString(), any())).thenReturn(new ReportExecutionTracker("t", "RIDES", "x"));

        spec = new ReportSpec();
        spec.setOutputFileName("daily");
        spec.setReportFormat(ReportFormatEnum.CSV);
        created = new ReportsMetadata();
        streamed = ResponseEntity.ok("stream");
        SystemConfiguration system = new SystemConfiguration();
        when(preparation.loadSystemConfig(anyString(), any(), any(), any(), any())).thenReturn(system);
        when(preparation.retrieveRowCountIfRequired(any(), any(), any())).thenReturn(
                CommonResponseObject.buildResponse(true, "ok", Map.of("found", 3L, "allowed", 100L), 200, Instant.now()));
        when(preparation.fetchReportData(any(), any(), any(), any(), any(), any())).thenReturn(mock(UnifiedDataIterator.class));
        when(dispatch.buildReportFileName(any(), anyString())).thenReturn("daily.csv");
        when(outcome.createMetadata(any(), anyString(), anyString(), anyString(), any(), any())).thenReturn(created);
        generated = new ReportExecutionResult();
        generated.setFilePath("s3://daily.csv");
        generated.setTotalRecords(3);
        when(dispatch.generateReportFile(any(), any(), any(), anyString(), any(), anyString())).thenReturn(generated);
        delivered = new DeliveryResult();
        delivered.setFilePath("s3://daily.csv");
        delivered.setFileSize(10);
        delivered.setDeliveryStatus(DeliveryStatus.SENT);
        when(dispatch.dispatchReport(anyString(), anyString(), anyString(), any(), any(), any())).thenReturn(delivered);
        doReturn(streamed).when(dispatch).streamResponse(any(), anyString(), any());
        doReturn(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("failed")).when(outcome)
                .handleGlobalFailure(any(), any(), any(), any(), any());
    }

    @AfterEach
    void tearDown() {
        TestAuth.clear();
    }

    @Test
    void aSmallReportIsStreamedBackToTheCaller() {
        ResponseEntity<?> response = service.triggerReport(spec, "RIDES", "m1");

        assertThat(response).isSameAs(streamed);
        assertThat(created.getTotalRecordsProcessed()).isEqualTo(3);
        assertThat(created.getFileSizeBytes()).isEqualTo(10);
        verify(outcome).finalizeExecution(eq(created), any(), any(), eq(generated));
        verify(events).publishUserNotification(any(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void aLargeReportIsEmailedInsteadOfStreamed() {
        generated.setTotalRecords(ReportsConstants.LARGE_REPORT_ROW_THRESHOLD + 1);
        spec.setEmailRecipients(List.of("merchant@example.com"));

        ResponseEntity<?> response = service.triggerReport(spec, "RIDES", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> body = (Map<String, Object>) ((CommonResponseObject) response.getBody()).getResponseObject();
        assertThat(body).containsEntry("emailSent", true).containsEntry("recipients", List.of("merchant@example.com"));

        spec.setEmailRecipients(null);
        Map<String, Object> noRecipients = (Map<String, Object>) ((CommonResponseObject) service
                .triggerReport(spec, "RIDES", null).getBody()).getResponseObject();
        assertThat(noRecipients).containsEntry("recipients", List.of());
    }

    @Test
    void anExceededLimitSwitchesPdfOrXlsxToCsv() {
        spec.setReportFormat(ReportFormatEnum.XLSX);
        when(preparation.retrieveRowCountIfRequired(any(), any(), any())).thenReturn(CommonResponseObject.buildResponse(true,
                "ok", Map.of("found", 500L, "allowed", 100L), 200, Instant.now()));

        service.triggerReport(spec, "RIDES", null);

        assertThat(spec.getReportFormat()).isEqualTo(ReportFormatEnum.CSV);
        assertThat(created.getExecutionContext()).containsEntry("formatFallbackApplied", true)
                .containsEntry("actualReportFormat", "CSV");
    }

    @Test
    void withinTheLimitOrWithoutAnAllowedCountTheFormatIsKept() {
        spec.setReportFormat(ReportFormatEnum.PDF);
        service.triggerReport(spec, "RIDES", null);
        assertThat(spec.getReportFormat()).isEqualTo(ReportFormatEnum.PDF);

        when(preparation.retrieveRowCountIfRequired(any(), any(), any()))
                .thenReturn(CommonResponseObject.buildResponse(true, "ok", "not a map", 200, Instant.now()));
        service.triggerReport(spec, "RIDES", null);
        assertThat(spec.getReportFormat()).isEqualTo(ReportFormatEnum.PDF);
        assertThat(created.getExecutionContext()).isNull();
    }

    @Test
    void failuresAreHandedToTheGlobalFailureHandler() throws Exception {
        when(preparation.loadSystemConfig(anyString(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("config down"));

        ResponseEntity<?> response = service.triggerReport(spec, "RIDES", null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        ArgumentCaptorHolder.verifyFailure(outcome);
    }

    @Test
    void thePipelineNeedsASignedInUser() {
        TestAuth.clear();
        assertThatThrownBy(() -> service.triggerReport(spec, "RIDES", null)).isInstanceOf(IllegalStateException.class);
        assertThat(CommonRequestObject.buildRequest(false, null, spec).getRequestObject()).isSameAs(spec);
    }

    private static final class ArgumentCaptorHolder {
        static void verifyFailure(ManualExecutionOutcomeService outcome) {
            org.mockito.ArgumentCaptor<CommonRequestObject> request = org.mockito.ArgumentCaptor
                    .forClass(CommonRequestObject.class);
            verify(outcome).handleGlobalFailure(request.capture(), any(), any(), any(), any(IllegalStateException.class));
            assertThat(request.getValue().getProductName()).isEqualTo("RIDES");
        }
    }
}
