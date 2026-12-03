package com.railcab.reports.generation.preview;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.EnumHelper.ProcessingStatus;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.generation.dto.InMemoryReportResult;
import com.railcab.reports.datasources.exception.DataSourceException;
import com.railcab.reports.generation.exception.ReportsExecutionException;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.config.ReportConfigService;
import com.railcab.reports.execution.ReportAccessScopeService;
import com.railcab.reports.generation.data.ReportDataService;
import com.railcab.reports.generation.writer.ReportFileGenerator;
import com.railcab.reports.util.report.UnifiedDataIterator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

@Service
@Slf4j
public class ReportPreviewService implements com.railcab.reports.generation.preview.ReportPreviewGenerator {

    private final ObjectMapper mapper;
    private final ReportConfigService configService;
    private final ReportDataService reportDataService;
    private final ReportFileGenerator reportFileGenerator;
    private final Executor reportGenerationExecutor;
    private final Executor mongoExecutor;
    private final ReportAccessScopeService reportAccessScopeService;

    public ReportPreviewService(ObjectMapper mapper,
                                ReportConfigService configService,
                                ReportDataService reportDataService,
                                ReportFileGenerator reportFileGenerator,
                                @Qualifier(ReportsConstants.BEAN_REPORTS_GENERATION_EXECUTOR) Executor reportGenerationExecutor,
                                @Qualifier(ReportsConstants.BEAN_MONGO_EXECUTOR) Executor mongoExecutor,
                                ReportAccessScopeService reportAccessScopeService) {
        this.mapper = mapper;
        this.configService = configService;
        this.reportDataService = reportDataService;
        this.reportFileGenerator = reportFileGenerator;
        this.reportGenerationExecutor = reportGenerationExecutor;
        this.mongoExecutor = mongoExecutor;
        this.reportAccessScopeService = reportAccessScopeService;
    }

    public ResponseEntity<?> triggerPreviewReport(CommonRequestObject reqObj) {
        ReportsMetadata metadata = new ReportsMetadata();
        metadata.setProductName(reqObj.getProductName());
        metadata.setFileStatus(EnumHelper.FileStatusEnum.IN_PROGRESS);
        metadata.setProcessingStatus(ProcessingStatus.IN_PROGRESS);
        metadata.setAttemptCount(1);
        try {
            if (reqObj == null || reqObj.getRequestObject() == null) {
                return ResponseEntity.badRequest().body(CommonResponseObject.buildResponse(false,
                        ReportsConstants.REQUEST_BODY_NULL, null, 400, Instant.now()));
            }
            ReportSpec request = mapper.convertValue(reqObj.getRequestObject(), ReportSpec.class);
            if (request == null || request.getOutputFileName() == null) {
                return ResponseEntity.badRequest()
                        .body(CommonResponseObject.buildResponse(false, ReportsConstants.INVALID_REPORT_NAME,
                                Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_GENERATION_ERROR),
                                400, Instant.now()));
            }
            ReportSpec configuredSpec = configService.loadSpecFromConfiguration(reqObj.getProductName(),
                    request.getOutputFileName());
            if (configuredSpec != null && !reportAccessScopeService.canAccess(configuredSpec)) {
                throw new AccessDeniedException("User is not allowed to access this report");
            }
            SystemConfiguration systemConfig = configService.fetchSystemConfig(reqObj.getProductName());
            if (systemConfig == null) {
                return ResponseEntity.badRequest()
                        .body(CommonResponseObject.buildResponse(false, ReportsConstants.SYSTEM_CONFIG_NOT_FOUND_MSG,
                                Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_CONFIG_MISSING),
                                400, Instant.now()));
            }

            CompletableFuture<UnifiedDataIterator> dataFuture = CompletableFuture.supplyAsync(() -> {
                try {
                    return reportDataService.fetchReportData(systemConfig, request, null);
                } catch (Exception e) {
                    throw new CompletionException(e);
                }
            }, mongoExecutor);
            UnifiedDataIterator dataSource = dataFuture.join();
            if (dataSource == null) {
                log.warn(ReportsConstants.LOG_DATA_SOURCE_NULL);
                return noDataResponse();
            }
            if (!dataSource.hasData()) {
                log.info(ReportsConstants.LOG_DATA_SOURCE_EMPTY);
                return noDataResponse();
            }
            log.info(ReportsConstants.LOG_DATA_SOURCE_READY);

            String filename = buildPreviewFileName(request);
            CompletableFuture<InMemoryReportResult> fileFuture = CompletableFuture.supplyAsync(() -> {
                try {
                    return reportFileGenerator.generatePreviewReportInMemory(dataSource, systemConfig, request,
                            filename, metadata);
                } catch (Exception e) {
                    throw new CompletionException(e);
                }
            }, reportGenerationExecutor);
            InMemoryReportResult result = fileFuture.join();
            return buildFileResponse(result, filename, request.getReportFormat());
        } catch (Exception e) {
            log.error(ReportsConstants.PREVIEW_GENERATION_FAILED_MSG, e);
            String failureCode = resolveFailureCode(e);
            String failureMessage = resolveFailureMessage(e, failureCode);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(CommonResponseObject.buildResponse(false,
                            failureMessage,
                            Map.of(ReportsConstants.KEY_FAILURE_CODE, failureCode), 500,
                            Instant.now()));
        }
    }

    private String resolveFailureCode(Exception e) {
        Throwable current = e;
        while (current != null) {
            if (current instanceof DataSourceException dex) {
                return dex.getCode();
            }
            if (current instanceof ReportsExecutionException rex && rex.getCode() != null && !rex.getCode().isBlank()) {
                return rex.getCode();
            }
            current = current.getCause();
        }
        return ReportsConstants.USER_CODE_GENERATION_ERROR;
    }

    private String resolveFailureMessage(Exception e, String failureCode) {
        if (ReportsConstants.USER_CODE_DATA_SOURCE_DOWN.equals(failureCode)) {
            return ReportsConstants.USER_MSG_DATA_SOURCE_DOWN;
        }
        Throwable current = e;
        while (current != null) {
            if (current instanceof DataSourceException || current instanceof ReportsExecutionException) {
                if (current.getMessage() != null && !current.getMessage().isBlank()) {
                    return current.getMessage();
                }
            }
            current = current.getCause();
        }
        return ReportsConstants.USER_MSG_GENERATION_ERROR;
    }

    private ResponseEntity<?> noDataResponse() {
        return ResponseEntity.ok(CommonResponseObject.buildResponse(true, ReportsConstants.NO_RECORDS_FOUND,
                Map.of(ReportsConstants.KEY_FAILURE_CODE, ReportsConstants.USER_CODE_NO_DATA), 200, Instant.now()));
    }

    private String buildPreviewFileName(ReportSpec request) {
        return request.getOutputFileName() + ReportsConstants.PREVIEW_SUFFIX
                + LocalDateTime.now().format(DateTimeFormatter.ofPattern(ReportsConstants.YYYYMMDD_HHMMSS))
                + ReportsConstants.DOT + request.getReportFormat().name().toLowerCase();
    }

    private ResponseEntity<?> buildFileResponse(InMemoryReportResult result, String filename,
                                                EnumHelper.ReportFormatEnum format) {
        ByteArrayResource resource = new ByteArrayResource(result.getFileBytes());
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(resolveContentType(format));
        headers.setContentDispositionFormData(ReportsConstants.ATTACHMENT, filename);
        return new ResponseEntity<>(resource, headers, HttpStatus.OK);
    }

    private MediaType resolveContentType(EnumHelper.ReportFormatEnum format) {
        return switch (format) {
            case CSV -> MediaType.parseMediaType(ReportsConstants.CONTENT_TYPE_TEXT_CSV);
            case XLSX -> MediaType.parseMediaType(ReportsConstants.CONTENT_TYPE_XLSX);
            case PDF -> MediaType.APPLICATION_PDF;
            default -> MediaType.APPLICATION_OCTET_STREAM;
        };
    }
}
