package com.railcab.reports.serviceImpl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.metadata.repository.ReportsMetadataRepository;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.domain.events.ReportDomainEventPublisher;
import com.railcab.reports.generation.dto.ReportExecutionResult;
import com.railcab.reports.generation.exception.ReportsExecutionException;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.execution.tracking.ReportExecutionTrackerBus;
import com.railcab.reports.generation.manual.outcome.ManualExecutionOutcomeService;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.delivery.ReportDeliveryService;
import com.railcab.reports.generation.metadata.ReportMetadataService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ManualExecutionOutcomeServiceTest {

    @Test
    void createMetadataShouldPersistQueuedMerchantLifecycleFields() {
        ReportMetadataService reportMetadataService = mock(ReportMetadataService.class);
        ReportsMetadataRepository reportsMetadataRepository = mock(ReportsMetadataRepository.class);
        ReportExecutionTrackerBus trackerBus = mock(ReportExecutionTrackerBus.class);
        ObjectMapper mapper = mock(ObjectMapper.class);
        ReportConfigService configService = mock(ReportConfigService.class);
        ReportDeliveryService deliveryService = mock(ReportDeliveryService.class);
        ReportDomainEventPublisher domainEventPublisher = mock(ReportDomainEventPublisher.class);

        ManualExecutionOutcomeService service = new ManualExecutionOutcomeService(
                reportMetadataService,
                reportsMetadataRepository,
                trackerBus,
                mapper,
                configService,
                deliveryService,
                domainEventPublisher
        );

        ReportSpec spec = new ReportSpec();
        spec.setExecutionBatchId("batch-1");
        ReportsMetadata metadata = new ReportsMetadata();
        when(reportMetadataService.createMetadataRecord(spec, "PRODUCT_1", "merchant.xlsx", "user-1", "merchant-1"))
                .thenReturn(metadata);
        ReportExecutionTracker tracker = new ReportExecutionTracker("corr-1", "PRODUCT_1", "manual");
        Instant queuedAt = Instant.now().minusSeconds(3);
        Instant executionStart = Instant.now().minusSeconds(1);

        ReportsMetadata actual = service.createMetadata(spec, "PRODUCT_1", "merchant.xlsx", "user-1", tracker,
                "merchant-1", executionStart, queuedAt, 2);

        assertEquals(metadata, actual);
        assertEquals(queuedAt, metadata.getQueuedAt());
        assertEquals(executionStart, metadata.getExecutionStartTime());
        assertEquals(2, metadata.getAttemptCount());
        assertEquals("batch-1", metadata.getParentRequestId());
        assertEquals("corr-1", metadata.getCorrelationId());
        assertNotNull(metadata.getExecutionSteps());
        assertTrue(metadata.getExecutionSteps().stream()
                .anyMatch(step -> step.getStage() == EnumHelper.ReportExecutionStage.CREATE_METADATA
                        && step.getStatus() == EnumHelper.StepStatus.COMPLETED));
        verify(reportsMetadataRepository).update(metadata);
    }

    @Test
    void finalizeExecutionShouldPersistCompletedLifecycleSteps() {
        ReportMetadataService reportMetadataService = mock(ReportMetadataService.class);
        ReportsMetadataRepository reportsMetadataRepository = mock(ReportsMetadataRepository.class);
        ReportExecutionTrackerBus trackerBus = mock(ReportExecutionTrackerBus.class);
        ObjectMapper mapper = mock(ObjectMapper.class);
        ReportConfigService configService = mock(ReportConfigService.class);
        ReportDeliveryService deliveryService = mock(ReportDeliveryService.class);
        ReportDomainEventPublisher domainEventPublisher = mock(ReportDomainEventPublisher.class);

        ManualExecutionOutcomeService service = new ManualExecutionOutcomeService(
                reportMetadataService,
                reportsMetadataRepository,
                trackerBus,
                mapper,
                configService,
                deliveryService,
                domainEventPublisher
        );

        ReportsMetadata metadata = new ReportsMetadata();
        metadata.setProductName("PRODUCT_1");
        ReportExecutionTracker tracker = new ReportExecutionTracker("corr-1", "PRODUCT_1", "manual");
        ReportSpec spec = new ReportSpec();
        spec.setOutputFileName("daily");
        ReportExecutionResult executionResult = new ReportExecutionResult();
        executionResult.setSpec(spec);

        service.finalizeExecution(metadata, tracker, Instant.now().minusSeconds(1), executionResult);

        assertEquals(EnumHelper.ExecutionStatus.COMPLETED, tracker.getStatus());
        assertTrue(tracker.getSteps().stream()
                .anyMatch(step -> step.getStage() == EnumHelper.ReportExecutionStage.METADATA_PERSISTED
                        && step.getStatus() == EnumHelper.StepStatus.COMPLETED));
        verify(reportMetadataService).persistExecution(eq(metadata), eq(tracker), any(Instant.class));
    }

    @Test
    void handleGlobalFailureShouldResolveExceptionFromCauseAndPersistFailureState() throws Exception {
        ReportMetadataService reportMetadataService = mock(ReportMetadataService.class);
        ReportsMetadataRepository reportsMetadataRepository = mock(ReportsMetadataRepository.class);
        ReportExecutionTrackerBus trackerBus = mock(ReportExecutionTrackerBus.class);
        ObjectMapper mapper = mock(ObjectMapper.class);
        ReportConfigService configService = mock(ReportConfigService.class);
        ReportDeliveryService deliveryService = mock(ReportDeliveryService.class);
        ReportDomainEventPublisher domainEventPublisher = mock(ReportDomainEventPublisher.class);

        ManualExecutionOutcomeService service = new ManualExecutionOutcomeService(
                reportMetadataService,
                reportsMetadataRepository,
                trackerBus,
                mapper,
                configService,
                deliveryService,
                domainEventPublisher
        );

        CommonRequestObject reqObj = new CommonRequestObject();
        reqObj.setProductName("PRODUCT_1");
        reqObj.setRequestObject(Map.of("outputFileName", "daily"));

        ReportExecutionTracker tracker = mock(ReportExecutionTracker.class);
        ReportExecutionStep step = new ReportExecutionStep();
        when(tracker.start(eq(EnumHelper.ReportExecutionStage.EXECUTION_FAILED), eq(ReportsConstants.EXECUTION_TYPE_MANUAL)))
                .thenReturn(step);
        when(tracker.getProductName()).thenReturn("PRODUCT_1");
        when(tracker.getReportName()).thenReturn("manual");
        when(tracker.getCorrelationId()).thenReturn("corr-1");

        ReportsMetadata metadata = new ReportsMetadata();
        metadata.setProductName("PRODUCT_1");
        ReportSpec requestSpec = new ReportSpec();
        requestSpec.setOutputFileName("daily");
        ReportSpec loadedSpec = new ReportSpec();
        loadedSpec.setOutputFileName("daily");
        SystemConfiguration systemConfig = new SystemConfiguration();
        systemConfig.setProductName("PRODUCT_1");

        when(mapper.convertValue(reqObj.getRequestObject(), ReportSpec.class)).thenReturn(requestSpec);
        when(configService.fetchSystemConfig("PRODUCT_1")).thenReturn(systemConfig);
        when(configService.loadSpecFromConfiguration("PRODUCT_1", "daily")).thenReturn(loadedSpec);
        doNothing().when(deliveryService).sendFailureNotification(
                eq("PRODUCT_1"), eq(null), eq("ROW_LIMIT"), eq("ROW_COUNT_EXCEEDED"), eq(loadedSpec), eq(systemConfig));

        Exception ex = new RuntimeException(new ReportsExecutionException("ROW_COUNT_EXCEEDED", "ROW_LIMIT"));
        ResponseEntity<?> response = service.handleGlobalFailure(reqObj, tracker, metadata, Instant.now(), ex);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals(EnumHelper.ProcessingStatus.FAILED, metadata.getProcessingStatus());
        assertEquals(EnumHelper.FileStatusEnum.FAILED, metadata.getFileStatus());
        assertEquals("ROW_COUNT_EXCEEDED", metadata.getFailureReason());
        assertEquals("ROW_LIMIT", metadata.getFailureCode());

        CommonResponseObject body = assertInstanceOf(CommonResponseObject.class, response.getBody());
        assertEquals("ROW_COUNT_EXCEEDED", body.getMessage());

        verify(reportMetadataService).persistExecution(eq(metadata), eq(tracker), any(Instant.class));
        verify(trackerBus).markFailed("PRODUCT_1", "manual", "corr-1", "ROW_COUNT_EXCEEDED");
        verify(trackerBus).removeTracker("PRODUCT_1", "manual", "corr-1");
        verify(deliveryService).sendFailureNotification(
                "PRODUCT_1", null, "ROW_LIMIT", "ROW_COUNT_EXCEEDED", loadedSpec, systemConfig);
        verify(domainEventPublisher).publishUserNotification(null, "Report Trigger Failed", "ROW_COUNT_EXCEEDED", "REPORTS", "FAILED");
    }
}
