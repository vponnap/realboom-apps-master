package com.railcab.reports.generation.delivery.sftp;

import com.railcab.reports.constants.EnumHelper.ReportExecutionStage;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.generation.metadata.model.ReportExecutionStep;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.generation.storage.sftp.SFTPService;
import com.railcab.reports.util.report.ReportDeliveryDecider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.concurrent.Executor;

@Service
@Slf4j
public class ReportSftpDeliveryService implements com.railcab.reports.generation.delivery.sftp.ReportSftpDispatchService {

    private final S3Service s3Service;
    private final SFTPService sftpService;
    private final ReportDeliveryDecider deliveryDecider;
    private final Executor reportDispatchExecutor;

    public ReportSftpDeliveryService(S3Service s3Service,
                                     SFTPService sftpService,
                                     ReportDeliveryDecider deliveryDecider,
                                     @Qualifier(ReportsConstants.BEAN_REPORTS_DISPATCH_EXECUTOR) Executor reportDispatchExecutor) {
        this.s3Service = s3Service;
        this.sftpService = sftpService;
        this.deliveryDecider = deliveryDecider;
        this.reportDispatchExecutor = reportDispatchExecutor;
    }

    public void deliverFromS3IfConfigured(String productName, String fileName, String s3Path, long fileSize,
                                          ReportSpec spec, SystemConfiguration conf, ReportExecutionTracker tracker) throws Exception {
        if (!deliveryDecider.shouldDeliverToSftp(conf, spec)) {
            log.info(ReportsConstants.LOG_DELIVERY_SFTP_SKIPPED);
            return;
        }

        log.info(ReportsConstants.LOG_DELIVERY_SFTP_ENABLED);
        ReportExecutionStep step = tracker.start(ReportExecutionStage.DELIVERY_SFTP,
                ReportsConstants.EXECUTION_TYPE_SCHEDULER);
        try (InputStream s3Stream = s3Service.getInputStream(s3Path, productName, conf.getFileStorageInfo())) {
            log.info(ReportsConstants.LOG_DELIVERY_SFTP_UPLOAD);
            sftpService.uploadStreamAsync(fileName, s3Stream, fileSize, productName, conf.getFileStorageInfo(),
                    reportDispatchExecutor).join();
            log.info(ReportsConstants.LOG_DELIVERY_SFTP_DONE);
        }
        tracker.complete(step, ReportsConstants.TRACKER_DELIVERED_SFTP);
    }
}
