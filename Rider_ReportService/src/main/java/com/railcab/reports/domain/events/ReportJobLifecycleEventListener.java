package com.railcab.reports.domain.events;

import com.railcab.reports.setup.audit.service.ReportLifecycleAuditPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ReportJobLifecycleEventListener {

    private final ReportLifecycleAuditPublisher reportLifecycleAuditPublisher;

    public ReportJobLifecycleEventListener(ReportLifecycleAuditPublisher reportLifecycleAuditPublisher) {
        this.reportLifecycleAuditPublisher = reportLifecycleAuditPublisher;
    }

    @EventListener
    public void onJobLifecycleEvent(ReportJobLifecycleEvent event) {
        if (event == null || event.metadata() == null || event.eventType() == null) {
            return;
        }
        switch (event.eventType()) {
            case JOB_ACCEPTED -> reportLifecycleAuditPublisher.jobAccepted(event.metadata(), event.userId());
            case JOB_STARTED -> reportLifecycleAuditPublisher.jobStarted(event.metadata(), event.userId());
            case JOB_COMPLETED -> reportLifecycleAuditPublisher.jobCompleted(event.metadata(), event.userId());
            case JOB_FAILED -> reportLifecycleAuditPublisher.jobFailed(event.metadata(), event.userId(), event.failureReason());
            case JOB_CANCELLED -> reportLifecycleAuditPublisher.jobCancelled(event.metadata(), event.userId());
        }
    }
}
