package com.railcab.reports.notification.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.notification.dto.CommunicationReqVO;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.notification.service.ReportCommunicationNotificationService;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Dedicated notifier for report completion/failure communication events.
 */
@Component
@Slf4j
public class ReportCommunicationNotifier implements ReportCommunicationNotificationService {

    private final WebClient reportsWebClient;
    private final ObjectMapper objectMapper;

    @Value("${email.notification.uri}")
    private String commUrl;

    @Value("${email.communication.id}")
    private String communicationId;

    public ReportCommunicationNotifier(@Qualifier("reportsWebClient") WebClient reportsWebClient,
                                       ObjectMapper objectMapper) {
        this.reportsWebClient = reportsWebClient;
        this.objectMapper = objectMapper;
    }

    public void notifyReportGenerated(ReportSpec spec, String presignedUrl) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("fileName", spec.getOutputFileName());
        payload.put("downloadLink", presignedUrl);
        sendEvent(EnumHelper.CommunicationEventEnum.REPORT_GENERATION_COMPLETED, payload, spec);
    }

    public void notifyReportFailure(ReportSpec spec, String failureCode, String failureMessage) {
        ObjectNode payload = objectMapper.createObjectNode();
        if (spec != null && spec.getOutputFileName() != null) {
            payload.put("fileName", spec.getOutputFileName());
        }
        payload.put("code", failureCode);
        payload.put("message", failureMessage);
        sendEvent(EnumHelper.CommunicationEventEnum.REPORT_GENERATION_FAILURE, payload, spec);
    }

    private void sendEvent(EnumHelper.CommunicationEventEnum event, ObjectNode payload, ReportSpec spec) {
        ArrayList<String> toEmails = new ArrayList<>(spec != null && spec.getEmailRecipients() != null
                ? spec.getEmailRecipients() : List.of());
        ArrayList<String> ccEmails = new ArrayList<>(spec != null && spec.getEmailCcRecipients() != null
                ? spec.getEmailCcRecipients() : List.of());

        CommunicationReqVO communicationReqVO = new CommunicationReqVO(
                communicationId,
                event,
                payload,
                toEmails,
                ccEmails,
                null,
                EnumHelper.InternalExternalEnum.EXTERNAL,
                null,
                true
        );

        ObjectNode finalRequest = objectMapper.createObjectNode();
        finalRequest.set("object", objectMapper.valueToTree(communicationReqVO));

        String requestJson;
        try {
            requestJson = objectMapper.writeValueAsString(finalRequest);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize request payload", e);
        }

        log.info("Sending notification alert for Event ={}", event);
        ResponseEntity<String> response = reportsWebClient.post()
                .uri(commUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(requestJson)
                .retrieve()
                .toEntity(String.class)
                .block();
        log.info("Notification alert response for {} : {}", event, response != null ? response.getBody() : null);
    }
}
