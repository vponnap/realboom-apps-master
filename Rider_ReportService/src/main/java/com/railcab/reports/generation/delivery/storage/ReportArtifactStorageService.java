package com.railcab.reports.generation.delivery.storage;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.generation.storage.s3.S3Service;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.concurrent.Executor;

@Service
@Slf4j
public class ReportArtifactStorageService implements com.railcab.reports.generation.delivery.storage.ReportArtifactStagingService {

    private final S3Service s3Service;
    private final Executor reportDispatchExecutor;

    public ReportArtifactStorageService(S3Service s3Service,
                                        @Qualifier(ReportsConstants.BEAN_REPORTS_DISPATCH_EXECUTOR) Executor reportDispatchExecutor) {
        this.s3Service = s3Service;
        this.reportDispatchExecutor = reportDispatchExecutor;
    }

    public com.railcab.reports.generation.delivery.storage.ReportArtifactStagingService.StagedArtifact stageToS3(
            String productName, String fileName, String reportFile, SystemConfiguration conf) throws Exception {
        String s3Path;
        long fileSize;
        if (reportFile.startsWith(ReportsConstants.HTTP_PREFIX)) {
            log.info(ReportsConstants.LOG_DELIVERY_ALREADY_IN_S3, reportFile);
            s3Path = reportFile;
            fileSize = s3Service.getS3FileSize(reportFile, productName, conf.getFileStorageInfo());
        } else {
            log.info(ReportsConstants.LOG_DELIVERY_LOCAL_FILE, reportFile);
            Path localPath = Paths.get(reportFile);
            fileSize = Files.size(localPath);
            log.info(ReportsConstants.LOG_DELIVERY_LOCAL_FILE_SIZE, fileSize);
            try (InputStream in = Files.newInputStream(localPath)) {
                log.info(ReportsConstants.LOG_DELIVERY_UPLOAD_S3);
                s3Path = s3Service.uploadStreamAsync(fileName, in, fileSize, productName, conf.getFileStorageInfo(),
                        reportDispatchExecutor).join();
                log.info(ReportsConstants.LOG_DELIVERY_S3_UPLOADED, s3Path);
            }
        }
        return new com.railcab.reports.generation.delivery.storage.ReportArtifactStagingService.StagedArtifact(s3Path, fileSize);
    }
}
