package com.rider.admin.integration.nms;

import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.IntegrationConstants;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import com.rider.admin.integration.uam.UamServiceTokenProvider;
import com.rider.admin.shared.security.SecurityConstants;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Sends one event notification through Rider_NMS ({@code POST /api/v1/nms/notify}) with a service token, through the
 * shared resilient caller. The request's {@code messageId} is NMS's idempotency key, so the call may be retried.
 * Failures surface as {@code riderException} (503 when NMS gives no answer); callers that must not fail on them catch it.
 */
@Component
public class NmsNotifyClient {

    private final WebClient nmsWebClient;
    private final UamServiceTokenProvider tokenProvider;
    private final ResilientCaller caller;

    public NmsNotifyClient(@Qualifier("nmsWebClient") WebClient nmsWebClient,
                           UamServiceTokenProvider tokenProvider,
                           ResilientCallers callers) {
        this.nmsWebClient = nmsWebClient;
        this.tokenProvider = tokenProvider;
        this.caller = callers.get(DownstreamDefaults.NMS);
    }

    /** Dispatches {@code request}; returns NMS's envelope (its {@code success} is false when every channel failed). */
    public JsonNode notify(NmsNotificationRequest request) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put(IntegrationConstants.NMS_MESSAGE_ID, request.messageId());
        envelope.put(IntegrationConstants.REQUEST_OBJECT, request);
        return InternalApiErrors.postIdempotent(IntegrationConstants.NMS_SERVICE, caller, () -> nmsWebClient.post()
                .uri(IntegrationConstants.NMS_NOTIFY_PATH)
                .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + tokenProvider.mintServiceToken())
                .header(IntegrationConstants.NMS_SOURCE_SERVICE_HEADER, request.sourceService())
                .bodyValue(envelope)
                .retrieve().bodyToMono(JsonNode.class));
    }
}
