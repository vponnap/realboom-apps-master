package com.railcab.train.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.TenantIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Sends train notifications through Rider_NMS ({@code POST /api/v1/nms/notify}). Never throws: a slow
 * or unreachable NMS must not undo a booking, cancellation or refund. The NMS template is named
 * {@code TRAIN_<event>}; the message id is unique per call, so NMS never drops one as a duplicate.
 * <p>
 * The call goes through a {@link ResilientCaller} (timeout, bulkhead, circuit breaker) as
 * {@link Idempotency#UNSAFE}: it is never retried, because a timed-out send may already have gone out and
 * a repeat (new message id) would notify the user twice. It runs on the caller's thread, bounded by the
 * call timeout; once the breaker opens it returns at once. If {@code railcab.train.nms.url} is empty the
 * notifier disables itself with a warning rather than calling a guessed localhost address.
 */
@Component
@ConditionalOnProperty(name = "railcab.train.nms.enabled", havingValue = "true", matchIfMissing = true)
public class NmsTrainNotifier implements TrainNotifier {
    private static final Logger log = LoggerFactory.getLogger(NmsTrainNotifier.class);

    /** Null when no NMS URL is configured: notifications are then skipped, never sent to a guessed address. */
    private final WebClient nms;
    private final String apiKey;
    private final ResilientCaller caller;

    public NmsTrainNotifier(WebClient.Builder builder,
                            ResilientCaller nmsResilientCaller,
                            @Value("${railcab.train.nms.url:}") String url,
                            @Value("${railcab.train.nms.api-key:}") String apiKey) {
        this.caller = nmsResilientCaller;
        this.apiKey = apiKey;
        if (url == null || url.isBlank()) {
            log.warn("train.notification.disabled reason=railcab.train.nms.url-not-configured "
                    + "(set NMS_SERVICE_URL, or railcab.train.nms.enabled=false to silence this)");
            this.nms = null;
        } else {
            this.nms = builder.baseUrl(url).filter(CorrelationIdPropagation.filter()).filter(TenantIdPropagation.filter()).build();
        }
    }

    @Override
    public void notifyUser(Recipient recipient, Event event, Map<String, String> params) {
        if (recipient == null || (isBlank(recipient.email()) && isBlank(recipient.phone()))) {
            return;
        }
        if (nms == null) {
            log.warn("train.notification.skipped event={} reason=nms-url-not-configured", event);
            return;
        }
        try {
            NmsRequest body = new NmsRequest(NotificationConstants.MESSAGE_ID_PREFIX + event + NotificationConstants.MESSAGE_ID_SEPARATOR + UUID.randomUUID(), new NmsPayload(
                    NotificationConstants.EVENT_PREFIX + event.name(), params == null ? Map.of() : params,
                    isBlank(recipient.email()) ? null : List.of(recipient.email()),
                    isBlank(recipient.phone()) ? null : recipient.phone(), null, null));
            caller.callBlocking(() -> {
                WebClient.RequestBodySpec request = nms.post().uri(NotificationConstants.NOTIFY_PATH);
                if (apiKey != null && !apiKey.isBlank()) {
                    request.header(NotificationConstants.API_KEY_HEADER, apiKey);
                }
                return request.bodyValue(body).retrieve().bodyToMono(String.class).defaultIfEmpty("");
            }, Idempotency.UNSAFE);
        } catch (DownstreamUnavailableException e) {
            log.warn("train.notification.failed event={} reason={}", event, e.reason());
        } catch (RuntimeException e) {
            log.warn("train.notification.failed event={} reason={}", event, e.getClass().getSimpleName());
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /** NMS envelope (same shape Rider_UAM sends). */
    record NmsRequest(String messageID, NmsPayload requestObject) {
    }

    /** NMS notification payload. */
    record NmsPayload(String event, Map<String, String> variables, List<String> toEmail, String toPhone,
                      List<String> fcmTokens, List<String> channels) {
    }
}
