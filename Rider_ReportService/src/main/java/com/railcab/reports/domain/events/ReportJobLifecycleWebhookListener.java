package com.railcab.reports.domain.events;

import com.railcab.reports.constants.ReportsConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
@Slf4j
public class ReportJobLifecycleWebhookListener {

    private final WebClient reportsWebClient;
    private final boolean webhookEnabled;
    private final String webhookUri;

    public ReportJobLifecycleWebhookListener(@Qualifier("reportsWebClient") WebClient reportsWebClient,
                                             @Value("${reports.domain-events.webhook.enabled:false}") boolean webhookEnabled,
                                             @Value("${reports.domain-events.webhook.uri:}") String webhookUri) {
        this.reportsWebClient = reportsWebClient;
        this.webhookEnabled = webhookEnabled;
        this.webhookUri = webhookUri;
    }

    @EventListener
    public void onJobLifecycleEvent(ReportJobLifecycleEvent event) {
        if (!webhookEnabled || event == null || event.eventType() == null || event.metadata() == null) {
            return;
        }
        if (!StringUtils.hasText(webhookUri)) {
            log.warn("Domain event webhook is enabled but URI is not configured");
            return;
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventType", event.eventType().name());
        payload.put("metadataId", event.metadata().getId());
        payload.put("productName", event.metadata().getProductName());
        payload.put("reportCode", event.metadata().getReportCode());
        payload.put("reportVersion", event.metadata().getReportVersion());
        payload.put("processingStatus", event.metadata().getProcessingStatus());
        payload.put("fileStatus", event.metadata().getFileStatus());
        payload.put("deliveryStatus", event.metadata().getDeliveryStatus());
        payload.put(ReportsConstants.KEY_FAILURE_CODE, event.metadata().getFailureCode());
        payload.put("failureReason", event.failureReason());
        payload.put("tenantId", event.metadata().getExecutionContext() != null
                ? event.metadata().getExecutionContext().get("tenantId") : null);
        payload.put("occurredAt", Instant.now().toString());

        try {
            ResponseEntity<Void> response = reportsWebClient.post()
                    .uri(webhookUri)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(payload)
                    .retrieve()
                    .toBodilessEntity()
                    .block();
            if (response != null && !response.getStatusCode().is2xxSuccessful()) {
                log.warn("Domain event webhook returned non-2xx status: {}", response.getStatusCode().value());
            }
        } catch (Exception ex) {
            log.warn("Failed to deliver job lifecycle webhook event", ex);
        }
    }
}
