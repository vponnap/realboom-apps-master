package com.railcab.wallet.adapter.out.nms;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.railcab.wallet.application.AlertConstants;
import com.railcab.wallet.domain.model.Alert;
import com.railcab.wallet.domain.port.AlertNotifier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.railcab.wallet.adapter.out.nms.NmsClientConstants.*;

/**
 * Hands an alert to Rider_NMS ({@code POST /api/v1/nms/notify}) as the WALLET_ALERT event, with its origin (source service,
 * alert type as event code, organization) so the message can be traced. The message id is the alert id, so NMS drops a repeat
 * and a retry after an unclear timeout cannot send twice.
 */
@Component
public class NmsAlertNotifier implements AlertNotifier {

    private final WebClient client;
    private final ResilientCaller caller;
    private final String apiKey;

    public NmsAlertNotifier(@Value("${railcab.nms.base-url:http://localhost:9111}") String baseUrl,
                            @Value("${railcab.nms.internal-api-key:}") String apiKey,
                            @Qualifier("nmsResilientCaller") ResilientCaller caller) {
        this.client = WebClient.builder().baseUrl(baseUrl.trim().replaceAll(TRAILING_SLASHES, "")).filter(CorrelationIdPropagation.filter()).build();
        this.caller = caller;
        this.apiKey = apiKey;
    }

    @Override
    public void notify(Alert alert, List<String> recipients) {
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put(VAR_ALERT_TYPE, alert.type().name());
        variables.put(VAR_ALERT_MESSAGE, alert.message());
        variables.put(VAR_APP_CODE, alert.appCode() == null ? "" : alert.appCode());
        Map<String, Object> request = new LinkedHashMap<>();
        request.put(FIELD_EVENT, AlertConstants.NMS_EVENT);
        request.put(FIELD_VARIABLES, variables);
        request.put(FIELD_TO_EMAIL, recipients);
        request.put(FIELD_SOURCE_SERVICE, AlertConstants.SOURCE_SERVICE);
        request.put(FIELD_EVENT_CODE, alert.type().name());
        request.put(FIELD_TENANT_ID, alert.tenantId());
        Map<String, Object> body = Map.of(FIELD_MESSAGE_ID, MESSAGE_ID_PREFIX + alert.id(), FIELD_REQUEST_OBJECT, request);
        caller.callBlocking(() -> {
            WebClient.RequestBodySpec spec = client.post().uri(NOTIFY_PATH);
            if (apiKey != null && !apiKey.isBlank()) {
                spec.header(API_KEY_HEADER, apiKey);
            }
            return spec.bodyValue(body).retrieve().bodyToMono(String.class).defaultIfEmpty("");
        }, Idempotency.SAFE);
    }
}
