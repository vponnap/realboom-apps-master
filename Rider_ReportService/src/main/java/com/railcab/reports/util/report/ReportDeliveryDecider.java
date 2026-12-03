package com.railcab.reports.util.report;

import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

/**
 * Decides delivery routing based on config and spec.
 */
@Component
public class ReportDeliveryDecider {

    /**
     * Determines if SFTP delivery should be used.
     */
    public boolean shouldDeliverToSftp(SystemConfiguration conf, ReportSpec spec) {
        if (conf == null || spec == null) {
            return false;
        }
        boolean sftpConfigured = conf.getFileStorageInfo() != null && conf.getFileStorageInfo().stream().anyMatch(
                f -> f.getProvider() == StorageCategoryEnum.CLOUD || f.getProvider() == StorageCategoryEnum.SFTP);
        if (!sftpConfigured) {
            return false;
        }
        return spec.getFileStorageChannel() == StorageCategoryEnum.SFTP;
    }
}

