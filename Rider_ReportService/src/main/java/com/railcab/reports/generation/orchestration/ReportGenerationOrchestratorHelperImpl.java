package com.railcab.reports.generation.orchestration;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

@Slf4j
@Component
public class ReportGenerationOrchestratorHelperImpl {

    private final SystemConfigurationRepository systemConfigurationRepository;

    public ReportGenerationOrchestratorHelperImpl(SystemConfigurationRepository systemConfigurationRepository) {
        this.systemConfigurationRepository = systemConfigurationRepository;
    }

    public SystemConfiguration getSystemConfiguration(String productName) {
        return systemConfigurationRepository.findByProductName(productName).orElse(null);
    }

    public FileStorageInfo getStorageConfiguration(SystemConfiguration systemConfig, EnumHelper.StorageCategoryEnum channel) {
        return systemConfig.getFileStorageInfo().stream().filter(info -> channel.name().equalsIgnoreCase(info.getProvider().name())).findFirst().orElse(null);
    }

    public String extractS3ObjectKey(String filePath) {
        try {
            String objectKey = URLDecoder.decode(filePath, StandardCharsets.UTF_8);
            objectKey = objectKey.replace(ReportsConstants.DOUBLE_QUOTE, ReportsConstants.EMPTY_STRING);
            if (objectKey.contains(ReportsConstants.AWS_DOMAIN)) {
                objectKey = objectKey.substring(objectKey.indexOf(ReportsConstants.AWS_DOMAIN) + ReportsConstants.AWS_DOMAIN.length());
            }
            log.info(ReportsConstants.LOG_FINAL_S3_KEY, objectKey);
            return objectKey;
        } catch (Exception e) {
            log.error(ReportsConstants.LOG_ERROR_PARSING_S3_KEY, filePath, e);
            throw new IllegalArgumentException(ReportsConstants.INVALID_S3_FILE_PATH);
        }
    }

    public ResponseEntity<?> buildNotFoundResponse(String message) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(message);
    }

    public ResponseEntity<?> buildBadRequestResponse(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(message);
    }

    public ResponseEntity<?> buildInternalErrorResponse(String message) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(message);
    }
}
