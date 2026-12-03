package com.railcab.reports.generation.delivery;

import com.railcab.reports.generation.delivery.dto.DeliveryResult;
import com.railcab.reports.execution.tracking.ReportExecutionTracker;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import jakarta.mail.MessagingException;

/**
 * Handles report delivery (upload + channel dispatch) and applies delivery results.
 */
public interface ReportDeliveryService {
    /**
     * Uploads and delivers the report via configured channels.
     */
    DeliveryResult sendToCommunicationChannelSync(String productName, String fileName, String reportFile,
            ReportSpec spec, SystemConfiguration conf, ReportExecutionTracker tracker);

    /**
     * Applies delivery outcome to report metadata.
     */
    void applyDeliveryResult(ReportsMetadata metadata, DeliveryResult result);

    void sendEmailGeneric(String productName, String fileName, byte[] fileBytes, String storedPath, boolean attach, ReportSpec spec, SystemConfiguration conf) throws MessagingException ;

    /**
     * Sends a failure notification email (no attachment) when a report fails.
     */
    void sendFailureNotification(String productName, String fileName, String failureCode, String failureMessage,
            ReportSpec spec, SystemConfiguration conf) throws MessagingException;
}

