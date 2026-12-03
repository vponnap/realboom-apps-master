package com.railcab.reports.generation.manual.preparation;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.exceptions.BadRequestException;
import com.railcab.reports.generation.exception.ConfigMissingException;
import com.railcab.reports.datasources.exception.DataSourceException;
import com.railcab.reports.generation.exception.NoDataFoundException;
import com.railcab.reports.generation.exception.ReportsExecutionException;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.generation.metadata.ReportsMetadataStateMachine;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.generation.data.ReportDataService;
import com.railcab.reports.generation.delivery.ReportDeliveryService;
import com.railcab.reports.generation.metadata.ReportMetadataService;
import com.railcab.reports.util.report.UnifiedDataIterator;
import com.railcab.reports.validation.spec.CompositeValidationSpecification;
import com.railcab.reports.validation.spec.ValidationFailure;
import com.railcab.reports.validation.spec.request.CommonRequestHasPayloadSpecification;
import com.railcab.reports.validation.spec.request.CommonRequestProductNameSpecification;
import jakarta.mail.MessagingException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

@Service
@Slf4j
public class ManualReportPreparationService {

    private static final CompositeValidationSpecification<CommonRequestObject> MANUAL_TRIGGER_REQUEST_SPEC =
            new CompositeValidationSpecification<>(java.util.List.of(
                    new CommonRequestHasPayloadSpecification(),
                    new CommonRequestProductNameSpecification()
            ));

    private final ReportConfigService configService;
    private final ReportDataService reportDataService;
    private final ReportMetadataService reportMetadataService;
    private final ReportDeliveryService deliveryService;
    private final Executor mongoExecutor;

    public ManualReportPreparationService(ReportConfigService configService,
                                          ReportDataService reportDataService,
                                          ReportMetadataService reportMetadataService,
                                          ReportDeliveryService deliveryService,
                                          @Qualifier(ReportsConstants.BEAN_MONGO_EXECUTOR) Executor mongoExecutor) {
        this.configService = configService;
        this.reportDataService = reportDataService;
        this.reportMetadataService = reportMetadataService;
        this.deliveryService = deliveryService;
        this.mongoExecutor = mongoExecutor;
    }

    public void validateRequest(CommonRequestObject reqObj, ReportExecutionTracker tracker) {
        ReportExecutionStep step = tracker.start(EnumHelper.ReportExecutionStage.REQUEST_VALIDATION,
                ReportsConstants.EXECUTION_TYPE_MANUAL);
        java.util.Optional<ValidationFailure> failure = MANUAL_TRIGGER_REQUEST_SPEC.validate(reqObj);
        if (failure.isPresent()) {
            tracker.fail(step, ReportsConstants.REQUEST_BODY_NULL_MSG, false);
            throw new BadRequestException(failure.get().message(), failure.get().code());
        }
        tracker.complete(step, ReportsConstants.REQUEST_VALIDATED_MSG);
    }

    public ReportSpec loadReportSpec(String productName, String outputFileName, ReportExecutionTracker tracker) {
        ReportExecutionStep step = tracker.start(EnumHelper.ReportExecutionStage.LOAD_REPORT_SPEC,
                ReportsConstants.EXECUTION_TYPE_MANUAL);
        ReportSpec spec = configService.loadSpecFromConfiguration(productName, outputFileName);
        if (spec == null) {
            tracker.fail(step, ReportsConstants.REPORT_SPEC_NOT_FOUND_MSG, false);
            throw new BadRequestException(ReportsConstants.SPEC_NOT_FOUND_MSG, ReportsConstants.USER_CODE_GENERATION_ERROR);
        }
        tracker.complete(step, ReportsConstants.REPORT_SPEC_LOADED_MSG);
        return spec;
    }

    public void validateRowCountIfRequired(ReportSpec spec, SystemConfiguration systemConfig, String merchantId) {
        if (spec.getReportFormat() != EnumHelper.ReportFormatEnum.XLSX
                && spec.getReportFormat() != EnumHelper.ReportFormatEnum.PDF) {
            return;
        }

        CommonResponseObject response = CompletableFuture
                .supplyAsync(() -> reportDataService.rowDataValidation(systemConfig, spec, merchantId), mongoExecutor)
                .join();

        if (!response.isSuccess() && isDataSourceDown(response)) {
            log.warn("Datasource temporarily unavailable during validation. Retrying once...");
            try {
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            response = CompletableFuture
                    .supplyAsync(() -> reportDataService.rowDataValidation(systemConfig, spec, merchantId), mongoExecutor)
                    .join();
        }

        if (!response.isSuccess()) {
            if (isDataSourceDown(response)) {
                log.warn("Datasource still initializing. Skipping row validation.");
                return;
            }
            throw new ReportsExecutionException(response.getMessage(), ReportsConstants.USER_CODE_ROW_COUNT_EXCEEDED);
        }
    }

    public CommonResponseObject retrieveRowCountIfRequired(ReportSpec spec, SystemConfiguration systemConfig, String merchantId) {
        if (spec.getReportFormat() != EnumHelper.ReportFormatEnum.XLSX
                && spec.getReportFormat() != EnumHelper.ReportFormatEnum.PDF) {
            return CommonResponseObject.buildResponse(true, "Count retrieval skipped", null, 200, Instant.now());
        }

        CommonResponseObject response = CompletableFuture
                .supplyAsync(() -> reportDataService.retrieveRowCount(systemConfig, spec, merchantId), mongoExecutor)
                .join();

        if (!response.isSuccess() && isDataSourceDown(response)) {
            log.warn("Datasource temporarily unavailable during count retrieval. Retrying once...");
            try {
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            response = CompletableFuture
                    .supplyAsync(() -> reportDataService.retrieveRowCount(systemConfig, spec, merchantId), mongoExecutor)
                    .join();
        }
        return response;
    }

    public SystemConfiguration loadSystemConfig(String productName, ReportSpec spec, ReportExecutionTracker tracker,
                                                ReportsMetadata metadata, Instant executionStart) throws MessagingException {
        long startTime = System.currentTimeMillis();
        String reportName = spec.getOutputFileName();
        log.info("Stage: LOAD_SYSTEM_CONFIGURATION started | Product: {} | Report: {}", productName, reportName);
        ReportExecutionStep step = tracker.start(EnumHelper.ReportExecutionStage.LOAD_SYSTEM_CONFIGURATION,
                ReportsConstants.EXECUTION_TYPE_MANUAL);
        try {
            SystemConfiguration systemConfig = configService.fetchSystemConfig(productName);
            if (systemConfig == null) {
                log.error("System configuration NOT FOUND | Product: {}", productName);
                handleSystemConfigFailure(productName, spec, tracker, metadata, executionStart, null, step);
                throw new ConfigMissingException(ReportsConstants.USER_MSG_CONFIG_MISSING, ReportsConstants.USER_CODE_CONFIG_MISSING);
            }
            if (Boolean.FALSE.equals(systemConfig.getActive())) {
                log.error("System configuration is INACTIVE | Product: {}", productName);
                handleSystemConfigFailure(productName, spec, tracker, metadata, executionStart, systemConfig, step);
                throw new ConfigMissingException(ReportsConstants.USER_MSG_CONFIG_MISSING, ReportsConstants.USER_CODE_CONFIG_MISSING);
            }
            tracker.complete(step, ReportsConstants.TRACKER_SYSTEM_CONFIG_LOADED);
            log.info("System configuration loaded successfully | Product: {} | TimeTaken: {} ms", productName,
                    System.currentTimeMillis() - startTime);
            return systemConfig;
        } catch (Exception ex) {
            log.error("Error while loading system configuration | Product: {} | Report: {}", productName, reportName, ex);
            throw ex;
        }
    }

    public UnifiedDataIterator fetchReportData(ReportSpec spec, SystemConfiguration systemConfig,
                                               ReportExecutionTracker tracker, ReportsMetadata metadata,
                                               String merchantId, Instant executionStart) {
        ReportExecutionStep step = tracker.start(EnumHelper.ReportExecutionStage.FETCH_REPORT_DATA,
                ReportsConstants.EXECUTION_TYPE_MANUAL);
        CompletableFuture<UnifiedDataIterator> dataFuture = CompletableFuture.supplyAsync(() -> {
            try {
                return reportDataService.fetchReportData(systemConfig, spec, merchantId);
            } catch (Exception e) {
                throw new CompletionException(e);
            }
        }, mongoExecutor);
        UnifiedDataIterator dataSource;
        try {
            dataSource = dataFuture.join();
        } catch (Exception ex) {
            tracker.fail(step, ReportsConstants.USER_MSG_DATA_SOURCE_DOWN, true);
            ReportsMetadataStateMachine.markFailed(metadata, EnumHelper.FileStatusEnum.FAILED,
                    ReportsConstants.USER_MSG_DATA_SOURCE_DOWN, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN);
            reportMetadataService.persistExecution(metadata, tracker, executionStart);
            throw new DataSourceException(ReportsConstants.USER_MSG_DATA_SOURCE_DOWN, ReportsConstants.USER_CODE_DATA_SOURCE_DOWN);
        }
        if (dataSource == null || !dataSource.hasData()) {
            tracker.fail(step, ReportsConstants.USER_MSG_NO_DATA, false);
            ReportsMetadataStateMachine.markFailed(metadata, EnumHelper.FileStatusEnum.FAILED,
                    ReportsConstants.USER_MSG_NO_DATA, ReportsConstants.USER_CODE_NO_DATA);
            metadata.setExecutionSteps(tracker.getSteps());
            reportMetadataService.persistExecution(metadata, tracker, executionStart);
            throw new NoDataFoundException(ReportsConstants.USER_MSG_NO_DATA, ReportsConstants.USER_CODE_NO_DATA);
        }
        tracker.complete(step, ReportsConstants.MONGO_DATA_FETCHED_MSG);
        return dataSource;
    }

    private void handleSystemConfigFailure(String productName, ReportSpec spec, ReportExecutionTracker tracker,
                                           ReportsMetadata metadata, Instant executionStart, SystemConfiguration systemConfig,
                                           ReportExecutionStep step) throws MessagingException {
        log.warn("Handling system configuration failure for Product: {} | Report: {}", productName, spec.getOutputFileName());
        tracker.fail(step, ReportsConstants.USER_MSG_CONFIG_MISSING, false);
        ReportsMetadataStateMachine.markFailed(metadata, EnumHelper.FileStatusEnum.FAILED,
                ReportsConstants.USER_MSG_CONFIG_MISSING, ReportsConstants.USER_CODE_CONFIG_MISSING);
        reportMetadataService.persistExecution(metadata, tracker, executionStart);
        deliveryService.sendFailureNotification(productName, spec.getOutputFileName(),
                ReportsConstants.USER_CODE_CONFIG_MISSING, ReportsConstants.USER_MSG_CONFIG_MISSING, spec, systemConfig);
    }

    private boolean isDataSourceDown(CommonResponseObject response) {
        if (response.getResponseObject() instanceof Map<?, ?> map) {
            Object code = map.get(ReportsConstants.KEY_FAILURE_CODE);
            return ReportsConstants.USER_CODE_DATA_SOURCE_DOWN.equals(code);
        }
        return false;
    }
}
