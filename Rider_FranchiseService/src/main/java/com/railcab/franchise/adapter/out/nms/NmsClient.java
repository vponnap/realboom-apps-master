package com.railcab.franchise.adapter.out.nms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.NmsProperties;
import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;

/**
 * Posts a notification to NMS through the shared {@link ResilientCaller}. The message id is made once per logical message, so
 * a retry after an ambiguous timeout carries the same id and NMS drops the repeat: the call is {@link Idempotency#SAFE}.
 */
@Component
class NmsClient {
    private static final Logger log = LoggerFactory.getLogger(NmsClient.class);

    private final WebClient client;
    private final ResilientCaller caller;
    private final ObjectMapper mapper;
    private final String apiKey;

    NmsClient(WebClient.Builder builder, NmsProperties properties, @Qualifier("nmsResilientCaller") ResilientCaller caller, ObjectMapper mapper) {
        this.client = builder.baseUrl(properties.baseUrl()).filter(CorrelationIdPropagation.filter()).build();
        this.caller = caller;
        this.mapper = mapper;
        this.apiKey = properties.internalApiKey();
    }

    /**
     * Sends the notification; true when NMS accepted it, false when it was dropped (the reason is logged, the address is not).
     */
    boolean send(NmsNotification notification) {
        String body;
        try {
            body = mapper.writeValueAsString(notification);
        } catch (JsonProcessingException e) {
            log.warn("NMS notification not sent, it could not be written: event={}", notification.requestObject().event());
            return false;
        }
        try {
            caller.callBlocking(() -> {
                WebClient.RequestBodySpec request = client.post().uri(NmsConstants.NOTIFY_PATH);
                if (apiKey != null && !apiKey.isBlank()) {
                    request.header(NmsConstants.API_KEY_HEADER, apiKey);
                }
                return request.contentType(MediaType.APPLICATION_JSON).bodyValue(body).retrieve().bodyToMono(String.class).defaultIfEmpty("");
            }, Idempotency.SAFE);
            return true;
        } catch (RuntimeException e) {
            log.warn("NMS notification dropped: event={}, entity={}, reason={}", notification.requestObject().event(),
                    notification.requestObject().entityId(), e.getClass().getSimpleName() + ": " + e.getMessage());
            return false;
        }
    }
}
