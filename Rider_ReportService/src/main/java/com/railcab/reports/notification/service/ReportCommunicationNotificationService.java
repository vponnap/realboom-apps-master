package com.railcab.reports.notification.service;

import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

public interface ReportCommunicationNotificationService {

    void notifyReportGenerated(ReportSpec spec, String presignedUrl);

    void notifyReportFailure(ReportSpec spec, String failureCode, String failureMessage);
}
