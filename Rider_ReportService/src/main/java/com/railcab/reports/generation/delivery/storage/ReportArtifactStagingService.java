package com.railcab.reports.generation.delivery.storage;

import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;

public interface ReportArtifactStagingService {

    record StagedArtifact(String s3Path, long fileSize) {}

    StagedArtifact stageToS3(String productName, String fileName, String reportFile, SystemConfiguration conf) throws Exception;
}
