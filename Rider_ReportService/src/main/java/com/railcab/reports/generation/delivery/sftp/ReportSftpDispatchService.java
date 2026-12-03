package com.railcab.reports.generation.delivery.sftp;

import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

public interface ReportSftpDispatchService {

    void deliverFromS3IfConfigured(String productName, String fileName, String s3Path, long fileSize,
                                   ReportSpec spec, SystemConfiguration conf, ReportExecutionTracker tracker) throws Exception;
}
