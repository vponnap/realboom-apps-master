package com.railcab.wallet.adapter.out.nms;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import com.railcab.wallet.application.AlertConstants;
import com.railcab.wallet.domain.model.Money;
import com.railcab.wallet.domain.port.FloatNotifier;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static com.railcab.wallet.adapter.out.nms.NmsClientConstants.*;

/**
 * Sends a float notice to the holder through Rider_NMS ({@code POST /api/v1/nms/notify}) with its origin (source service, event
 * code, triggering user, entity, correlation id, organization). Fire and forget: the call runs on a small bounded executor
 * after the posting has committed, goes through {@link ResilientCaller}, and a failure or a full queue is logged and dropped.
 * The message id is derived from the notice's key, so NMS drops a repeat.
 */
@Component
public class NmsFloatNotifier implements FloatNotifier {

    private static final Logger log = LoggerFactory.getLogger(NmsFloatNotifier.class);

    private final WebClient client;
    private final ResilientCaller caller;
    private final String apiKey;
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(1, 2, 30, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(FLOAT_QUEUE_CAPACITY), new ThreadPoolExecutor.AbortPolicy());

    public NmsFloatNotifier(@Value("${railcab.nms.base-url:http://localhost:9111}") String baseUrl,
                            @Value("${railcab.nms.internal-api-key:}") String apiKey,
                            @Qualifier("nmsResilientCaller") ResilientCaller caller) {
        this.client = WebClient.builder().baseUrl(baseUrl.trim().replaceAll(TRAILING_SLASHES, ""))
                .filter(CorrelationIdPropagation.filter()).build();
        this.caller = caller;
        this.apiKey = apiKey;
    }

    @Override
    public void notifyHolder(FloatNotice notice) {
        try {
            executor.execute(() -> send(notice));
        } catch (RejectedExecutionException e) {
            log.warn("Float notice {} dropped: the notification queue is full", notice.eventCode());
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }

    /** Builds the NMS request of a notice (visible for tests). */
    static Map<String, Object> body(FloatNotice notice) {
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put(VAR_BALANCE, text(notice.balance()));
        variables.put(VAR_THRESHOLD, text(notice.threshold()));
        variables.put(VAR_CREDIT_LIMIT, text(notice.creditLimit()));
        variables.put(VAR_ATTEMPTED_AMOUNT, text(notice.attemptedAmount()));
        Map<String, Object> request = new LinkedHashMap<>();
        request.put(FIELD_EVENT, notice.eventCode());
        request.put(FIELD_VARIABLES, variables);
        request.put(FIELD_USER_IDS, List.of(notice.userId()));
        request.put(FIELD_SOURCE_SERVICE, AlertConstants.SOURCE_SERVICE);
        request.put(FIELD_EVENT_CODE, notice.eventCode());
        request.put(FIELD_TRIGGERING_USER_ID, notice.userId());
        request.put(FIELD_ENTITY_TYPE, ENTITY_FLOAT_ACCOUNT);
        request.put(FIELD_ENTITY_ID, notice.accountId());
        request.put(FIELD_CORRELATION_ID, notice.correlationId());
        request.put(FIELD_TENANT_ID, notice.tenantId());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put(FIELD_MESSAGE_ID, FLOAT_MESSAGE_ID_PREFIX + notice.messageKey());
        body.put(FIELD_REQUEST_OBJECT, request);
        return body;
    }

    private void send(FloatNotice notice) {
        try {
            Map<String, Object> body = body(notice);
            caller.callBlocking(() -> {
                WebClient.RequestBodySpec spec = client.post().uri(NOTIFY_PATH);
                if (apiKey != null && !apiKey.isBlank()) {
                    spec.header(API_KEY_HEADER, apiKey);
                }
                return spec.bodyValue(body).retrieve().bodyToMono(String.class).defaultIfEmpty("");
            }, Idempotency.SAFE);
        } catch (RuntimeException e) {
            log.warn("Float notice {} for account {} could not be sent: {}", notice.eventCode(), notice.accountId(), e.toString());
        }
    }

    private static String text(Money money) {
        return money == null ? "" : money.value().toPlainString();
    }
}
