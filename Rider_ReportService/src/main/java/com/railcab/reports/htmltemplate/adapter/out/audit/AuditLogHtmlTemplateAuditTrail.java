package com.railcab.reports.htmltemplate.adapter.out.audit;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateAuditTrail;
import com.railcab.reports.setup.audit.dto.TraceInfo;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.audit.service.AuditLogService;

import lombok.extern.slf4j.Slf4j;

/**
 * {@link HtmlTemplateAuditTrail} on the service's audit log (the same store and shape as the report-job lifecycle
 * events): one entry per change, action {@code HTML_TEMPLATE_CREATE|UPDATE|DELETE}, with a JSON payload that holds who,
 * when, which template and the body's SHA-256 and size before and after. The body itself is never written. The entry is
 * stamped with the caller's organization by the audit store.
 */
@Slf4j
public class AuditLogHtmlTemplateAuditTrail implements HtmlTemplateAuditTrail {

    static final String ACTION_PREFIX = "HTML_TEMPLATE_";
    static final String OBJECT_CLASS = "report-template";
    static final String TRACE_TYPE = "DOMAIN";
    static final String RESOURCE_PREFIX = ReportsConstants.API_TEMPLATECONFIG + "/html/";
    static final String IP_SYSTEM = "system";

    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    public AuditLogHtmlTemplateAuditTrail(AuditLogService auditLogService, ObjectMapper objectMapper) {
        this.auditLogService = auditLogService;
        this.objectMapper = objectMapper;
    }

    @Override
    public void record(Change change) {
        if (change == null) {
            return;
        }
        try {
            String resource = RESOURCE_PREFIX + change.templateId();
            AuditLogEntry entry = new AuditLogEntry();
            entry.setUserId(change.actor());
            entry.setAction(ACTION_PREFIX + change.action().name());
            entry.setResource(resource);
            entry.setTimestamp(change.at());
            entry.setLoggedDateTime(change.at());
            entry.setIp(IP_SYSTEM);
            entry.setCollectionId(ReportsConstants.COLLECTION_TEMPLATE_CONFIG);
            entry.setObjectClass(OBJECT_CLASS);
            entry.setIsSuccess(true);
            entry.setTrace(new TraceInfo(TRACE_TYPE, resource, 200, change.actor(), null, null, null));
            entry.setRequestBody(Base64.getEncoder().encodeToString(payload(change).getBytes(StandardCharsets.UTF_8)));
            auditLogService.log(entry);
        } catch (JsonProcessingException | RuntimeException ex) {
            log.warn("Could not record HTML template audit event {} for template {}", change.action(),
                    change.templateId(), ex);
        }
    }

    private String payload(Change change) throws JsonProcessingException {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("event", ACTION_PREFIX + change.action().name());
        payload.put("templateId", change.templateId());
        payload.put("templateCode", change.templateCode());
        payload.put("templateName", change.templateName());
        payload.put("productName", change.productName());
        payload.put("version", change.version());
        payload.put("actor", change.actor());
        payload.put("timestamp", change.at() == null ? null : change.at().toString());
        payload.put("before", fingerprint(change.before()));
        payload.put("after", fingerprint(change.after()));
        return objectMapper.writeValueAsString(payload);
    }

    private static Map<String, Object> fingerprint(BodyFingerprint fingerprint) {
        if (fingerprint == null) {
            return null;
        }
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("sha256", fingerprint.sha256());
        map.put("bytes", fingerprint.bytes());
        return map;
    }
}
