package com.railcab.reports.setup.audit.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.audit.dto.TraceInfo;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.generation.metadata.model.ReportsMetadata;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class ReportLifecycleAuditPublisher {

    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    public void jobAccepted(ReportsMetadata metadata, String userId) {
        publish(ReportsConstants.AUDIT_EVENT_JOB_ACCEPTED, metadata, userId, true, 202, null);
    }

    public void jobStarted(ReportsMetadata metadata, String userId) {
        publish(ReportsConstants.AUDIT_EVENT_JOB_STARTED, metadata, userId, true, 200, null);
    }

    public void jobCompleted(ReportsMetadata metadata, String userId) {
        publish(ReportsConstants.AUDIT_EVENT_JOB_COMPLETED, metadata, userId, true, 200, null);
    }

    public void jobFailed(ReportsMetadata metadata, String userId, String failureReason) {
        publish(ReportsConstants.AUDIT_EVENT_JOB_FAILED, metadata, userId, false, 500, failureReason);
    }

    public void jobCancelled(ReportsMetadata metadata, String userId) {
        publish(ReportsConstants.AUDIT_EVENT_JOB_CANCELLED, metadata, userId, true, 200, null);
    }

    private void publish(String event, ReportsMetadata metadata, String userId, boolean success, int status,
            String failureReason) {
        if (metadata == null || !StringUtils.hasText(metadata.getId())) {
            return;
        }

        try {
            String actor = StringUtils.hasText(userId) ? userId : metadata.getTriggeredBy();
            String resource = ReportsConstants.API_REPORTS_V1 + ReportsConstants.PATH_JOBS + "/" + metadata.getId();
            Instant now = Instant.now();

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("event", event);
            payload.put("jobId", metadata.getId());
            payload.put("productName", metadata.getProductName());
            payload.put("reportCode", metadata.getReportCode());
            payload.put("reportVersion", metadata.getReportVersion());
            payload.put("processingStatus", metadata.getProcessingStatus());
            payload.put("fileStatus", metadata.getFileStatus());
            payload.put("deliveryStatus", metadata.getDeliveryStatus());
            payload.put(ReportsConstants.KEY_FAILURE_CODE, metadata.getFailureCode());
            payload.put("failureReason", failureReason != null ? failureReason : metadata.getFailureReason());
            payload.put("timestamp", now);

            String payloadJson = objectMapper.writeValueAsString(payload);

            AuditLogEntry entry = new AuditLogEntry();
            entry.setUserId(actor);
            entry.setAction("JOB_LIFECYCLE");
            entry.setResource(resource);
            entry.setTimestamp(now);
            entry.setIp("system");
            entry.setCollectionId(ReportsConstants.COLLECTION_REPORTS_METADATA);
            entry.setObjectClass("report-job");
            entry.setIsSuccess(success);
            entry.setLoggedDateTime(now);
            entry.setTrace(new TraceInfo("ASYNC", resource, status, actor, null, null, null));
            entry.setRequestBody(Base64.getEncoder().encodeToString(payloadJson.getBytes(StandardCharsets.UTF_8)));

            auditLogService.log(entry);
        } catch (Exception ex) {
            log.debug("Failed to publish report lifecycle audit event {}", event, ex);
        }
    }
}
