package com.railcab.reports.serviceImpl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.delivery.dto.DeliveryResult;
import com.railcab.reports.generation.dto.ReportExecutionResult;
import com.railcab.reports.domain.events.ReportDomainEventPublisher;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.execution.tracking.ReportExecutionTrackerBus;
import com.railcab.reports.execution.command.ReportExecutionCommandRunner;
import com.railcab.reports.generation.manual.outcome.ManualExecutionOutcomeService;
import com.railcab.reports.generation.manual.dispatch.ManualReportDispatchService;
import com.railcab.reports.generation.manual.ManualReportExecutionService;
import com.railcab.reports.generation.manual.preparation.ManualReportPreparationService;
import com.railcab.reports.generation.manual.queue.MerchantReportJobService;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.security.ReportsPrincipal;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.execution.ReportAccessScopeService;
import com.railcab.reports.util.report.UnifiedDataIterator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ManualReportExecutionServiceTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void triggerReportShouldDelegateToGlobalFailureHandlerWhenRequestParsingFails() {
        ReportExecutionTrackerBus trackerBus = mock(ReportExecutionTrackerBus.class);
        ObjectMapper mapper = mock(ObjectMapper.class);
        ManualReportPreparationService preparationService = mock(ManualReportPreparationService.class);
        ManualExecutionOutcomeService outcomeService = mock(ManualExecutionOutcomeService.class);
        ManualReportDispatchService dispatchService = mock(ManualReportDispatchService.class);
        ReportDomainEventPublisher domainEventPublisher = mock(ReportDomainEventPublisher.class);
        ReportExecutionCommandRunner commandRunner = new ReportExecutionCommandRunner();
        ReportAccessScopeService reportAccessScopeService = mock(ReportAccessScopeService.class);
        MerchantReportJobService merchantReportJobService = mock(MerchantReportJobService.class);

        ManualReportExecutionService service = new ManualReportExecutionService(
                trackerBus,
                mapper,
                preparationService,
                outcomeService,
                dispatchService,
                domainEventPublisher,
                commandRunner,
                reportAccessScopeService,
                merchantReportJobService
        );

        setAuthenticatedUser("tester");

        CommonRequestObject reqObj = new CommonRequestObject();
        reqObj.setProductName("PRODUCT_1");
        reqObj.setRequestObject(Map.of("outputFileName", "daily"));

        ReportExecutionTracker tracker = mock(ReportExecutionTracker.class);
        when(trackerBus.createTracker(eq("PRODUCT_1"), any())).thenReturn(tracker);
        when(mapper.convertValue(reqObj.getRequestObject(), ReportSpec.class))
                .thenThrow(new IllegalArgumentException("invalid payload"));

        ResponseEntity<Object> failureResponse = ResponseEntity.badRequest().body("failed");
        doReturn(failureResponse).when(outcomeService)
                .handleGlobalFailure(eq(reqObj), eq(tracker), any(ReportsMetadata.class), any(Instant.class), any(Exception.class));

        ResponseEntity<?> actual = service.triggerReport(reqObj);

        assertSame(failureResponse, actual);
        verify(outcomeService).handleGlobalFailure(eq(reqObj), eq(tracker), any(ReportsMetadata.class), any(Instant.class), any(Exception.class));
    }

    @Test
    void triggerReportShouldExecuteNonMerchantFlowAndReturnDispatchStreamResponse() throws Exception {
        ReportExecutionTrackerBus trackerBus = mock(ReportExecutionTrackerBus.class);
        ObjectMapper mapper = mock(ObjectMapper.class);
        ManualReportPreparationService preparationService = mock(ManualReportPreparationService.class);
        ManualExecutionOutcomeService outcomeService = mock(ManualExecutionOutcomeService.class);
        ManualReportDispatchService dispatchService = mock(ManualReportDispatchService.class);
        ReportDomainEventPublisher domainEventPublisher = mock(ReportDomainEventPublisher.class);
        ReportExecutionCommandRunner commandRunner = new ReportExecutionCommandRunner();
        ReportAccessScopeService reportAccessScopeService = mock(ReportAccessScopeService.class);
        MerchantReportJobService merchantReportJobService = mock(MerchantReportJobService.class);

        ManualReportExecutionService service = new ManualReportExecutionService(
                trackerBus,
                mapper,
                preparationService,
                outcomeService,
                dispatchService,
                domainEventPublisher,
                commandRunner,
                reportAccessScopeService,
                merchantReportJobService
        );

        setAuthenticatedUser("tester");

        CommonRequestObject reqObj = new CommonRequestObject();
        reqObj.setProductName("PRODUCT_1");
        reqObj.setRequestObject(Map.of("outputFileName", "daily"));

        ReportExecutionTracker tracker = mock(ReportExecutionTracker.class);
        when(trackerBus.createTracker(eq("PRODUCT_1"), any())).thenReturn(tracker);

        ReportSpec requestSpec = new ReportSpec();
        requestSpec.setOutputFileName("daily");
        requestSpec.setMerchantSpecific(false);

        ReportSpec loadedSpec = new ReportSpec();
        loadedSpec.setOutputFileName("daily");
        loadedSpec.setMerchantSpecific(false);
        loadedSpec.setReportFormat(EnumHelper.ReportFormatEnum.CSV);
        loadedSpec.setHeaderColumns(Collections.emptyList());

        when(mapper.convertValue(reqObj.getRequestObject(), ReportSpec.class)).thenReturn(requestSpec);
        doNothing().when(preparationService).validateRequest(reqObj, tracker);
        when(preparationService.loadReportSpec("PRODUCT_1", "daily", tracker)).thenReturn(loadedSpec);
        when(reportAccessScopeService.canAccess(loadedSpec)).thenReturn(true);

        SystemConfiguration systemConfiguration = new SystemConfiguration();
        systemConfiguration.setProductName("PRODUCT_1");
        when(preparationService.loadSystemConfig(eq("PRODUCT_1"), eq(loadedSpec), eq(tracker), any(ReportsMetadata.class), any(Instant.class)))
                .thenReturn(systemConfiguration);
        when(preparationService.retrieveRowCountIfRequired(loadedSpec, systemConfiguration, null))
                .thenReturn(CommonResponseObject.buildResponse(true, "ok", Map.of("found", 10L, "allowed", 100L),
                        200, Instant.now()));
        doNothing().when(preparationService).validateRowCountIfRequired(loadedSpec, systemConfiguration, null);

        UnifiedDataIterator iterator = mock(UnifiedDataIterator.class);
        when(preparationService.fetchReportData(eq(loadedSpec), eq(systemConfiguration), eq(tracker), any(ReportsMetadata.class), eq(null), any(Instant.class)))
                .thenReturn(iterator);

        when(dispatchService.buildReportFileName(loadedSpec, "PRODUCT_1")).thenReturn("daily.csv");

        ReportsMetadata createdMetadata = new ReportsMetadata();
        createdMetadata.setId("meta-1");
        when(outcomeService.createMetadata(eq(loadedSpec), eq("PRODUCT_1"), eq("daily.csv"), eq("tester"), eq(tracker), eq(null)))
                .thenReturn(createdMetadata);

        ReportExecutionResult executionResult = new ReportExecutionResult("s3://daily.csv", loadedSpec, 100L, 10L,
                50L, 200.0, 0.0, 10L, Instant.now());
        when(dispatchService.generateReportFile(iterator, systemConfiguration, loadedSpec, "daily.csv", createdMetadata, "PRODUCT_1"))
                .thenReturn(executionResult);

        DeliveryResult deliveryResult = new DeliveryResult();
        deliveryResult.setFilePath("s3://daily.csv");
        deliveryResult.setFileSize(100L);
        deliveryResult.setDeliveryStatus(EnumHelper.DeliveryStatus.SENT);
        when(dispatchService.dispatchReport("PRODUCT_1", "daily.csv", "s3://daily.csv", loadedSpec, systemConfiguration, tracker))
                .thenReturn(deliveryResult);

        ResponseEntity<Object> expected = ResponseEntity.ok("stream");
        doReturn(expected).when(dispatchService).streamResponse(deliveryResult, "daily.csv", systemConfiguration);

        ResponseEntity<?> actual = service.triggerReport(reqObj);

        assertSame(expected, actual);
        verify(outcomeService).finalizeExecution(eq(createdMetadata), eq(tracker), any(Instant.class), eq(executionResult));
        verify(domainEventPublisher).publishUserNotification(
                eq(null),
                eq("Report Generated Successfully"),
                eq("Your report 'daily.csv' has been generated successfully."),
                eq("REPORTS"),
                eq("SUCCESS"));
    }

    private void setAuthenticatedUser(String username) {
        ReportsPrincipal principal = new ReportsPrincipal(username, null, Collections.emptyList(), "tenant-a", false);
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(principal, "n/a", Collections.emptyList()));
    }
}
