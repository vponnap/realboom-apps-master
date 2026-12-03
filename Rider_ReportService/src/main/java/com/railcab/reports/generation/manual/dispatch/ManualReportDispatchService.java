package com.railcab.reports.generation.manual.dispatch;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.delivery.dto.DeliveryResult;
import com.railcab.reports.generation.dto.ReportExecutionResult;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.delivery.ReportDeliveryService;
import com.railcab.reports.generation.writer.ReportFileGenerator;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.util.report.ReportFileNameBuilder;
import com.railcab.reports.util.report.UnifiedDataIterator;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Service
public class ManualReportDispatchService {

    private final ReportFileGenerator reportFileGenerator;
    private final ReportDeliveryService deliveryService;
    private final S3Service s3service;
    private final Executor reportsDispatchExecutor;
    private final Executor reportGenerationExecutor;
    private final ReportFileNameBuilder reportFileNameBuilder;

    public ManualReportDispatchService(ReportFileGenerator reportFileGenerator,
                                       ReportDeliveryService deliveryService,
                                       S3Service s3service,
                                       @Qualifier(ReportsConstants.BEAN_REPORTS_DISPATCH_EXECUTOR) Executor reportsDispatchExecutor,
                                       @Qualifier(ReportsConstants.BEAN_REPORTS_GENERATION_EXECUTOR) Executor reportGenerationExecutor,
                                       ReportFileNameBuilder reportFileNameBuilder) {
        this.reportFileGenerator = reportFileGenerator;
        this.deliveryService = deliveryService;
        this.s3service = s3service;
        this.reportsDispatchExecutor = reportsDispatchExecutor;
        this.reportGenerationExecutor = reportGenerationExecutor;
        this.reportFileNameBuilder = reportFileNameBuilder;
    }

    public String buildReportFileName(ReportSpec spec, String productName) {
        return reportFileNameBuilder.buildReportFileName(spec, productName);
    }

    public ReportExecutionResult generateReportFile(UnifiedDataIterator dataSource, SystemConfiguration systemConfig,
                                                    ReportSpec spec, String fileName, ReportsMetadata metadata,
                                                    String productName) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return reportFileGenerator.generateReportSync(dataSource, systemConfig, spec, fileName, metadata, productName);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, reportGenerationExecutor).join();
    }

    public ReportExecutionResult generateReportFileChunk(UnifiedDataIterator dataSource, SystemConfiguration systemConfig,
                                                         ReportSpec spec, String fileName, ReportsMetadata metadata,
                                                         String productName, long maxRecords, boolean closeDataSource) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return reportFileGenerator.generateReportChunkSync(dataSource, systemConfig, spec, fileName, metadata,
                        productName, maxRecords, closeDataSource);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }, reportGenerationExecutor).join();
    }

    public DeliveryResult dispatchReport(String productName, String fileName, String filePath, ReportSpec spec,
                                         SystemConfiguration systemConfig, ReportExecutionTracker tracker) {
        return CompletableFuture.supplyAsync(() -> deliveryService.sendToCommunicationChannelSync(productName, fileName,
                filePath, spec, systemConfig, tracker), reportsDispatchExecutor).join();
    }

    public ResponseEntity<?> streamResponse(DeliveryResult deliveryResult, String fileName, SystemConfiguration systemConfig) {
        InputStream stream = s3service.getObjectStream(deliveryResult.getFilePath(), systemConfig.getProductName(),
                systemConfig.getFileStorageInfo());
        InputStreamResource resource = new InputStreamResource(stream);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDispositionFormData(ReportsConstants.ATTACHMENT, fileName);
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        return new ResponseEntity<>(resource, headers, HttpStatus.OK);
    }
}
