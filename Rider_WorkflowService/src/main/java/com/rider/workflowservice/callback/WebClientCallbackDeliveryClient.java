package com.rider.workflowservice.callback;

import com.railcab.resilient.CorrelationIdPropagation;
import com.railcab.resilient.DownstreamUnavailableException;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.net.URI;
import java.time.Duration;

/**
 * Delivers a callback with the service-identity WebClient. The call carries an {@code Idempotency-Key}, so repeating it
 * is safe and it runs as a SAFE {@link ResilientCaller} call (timeout, breaker, quick in-call retries); the database
 * retry job on top of it covers longer outages. Only the status code or reason is kept: response bodies and exception
 * messages can echo URLs or credentials.
 */
@Slf4j
@Component
public class WebClientCallbackDeliveryClient implements CallbackDeliveryClient {

    private final WebClient webClient;
    private final ResilientCaller caller;

    public WebClientCallbackDeliveryClient(@Qualifier("callbackWebClient") WebClient callbackWebClient,
                                           @Value("${workflow.http.callback-timeout-ms:10000}") long timeoutMs) {
        this.webClient = callbackWebClient;
        // Each callback goes to a different, owner-chosen URL but through one breaker: a dead owner trips it for the
        // others too, which is acceptable since the retry job tries again later.
        this.caller = new ResilientCaller("workflow-callback",
                ResilienceProfile.defaults().withCallTimeout(Duration.ofMillis(Math.max(timeoutMs, 1000))).withMaxAttempts(2));
    }

    @Override
    public DeliveryResult deliver(String callbackUrl, String idempotencyKey, String payloadJson, String correlationId) {
        try {
            caller.callBlocking(() -> {
                WebClient.RequestBodySpec request = webClient.post().uri(URI.create(callbackUrl))
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(CallbackConstants.IDEMPOTENCY_HEADER, idempotencyKey);
                if (correlationId != null) {
                    request = request.header(CorrelationIdPropagation.HEADER, correlationId);
                }
                return request.bodyValue(payloadJson).retrieve().toBodilessEntity();
            }, Idempotency.SAFE);
            return DeliveryResult.ok();
        } catch (WebClientResponseException e) {
            return DeliveryResult.failed("Owner answered HTTP " + e.getStatusCode().value());
        } catch (DownstreamUnavailableException e) {
            return DeliveryResult.failed("Owner not reachable (" + e.reason() + ")");
        } catch (RuntimeException e) {
            log.warn("workflow.callback.call-failed key={} reason={}", idempotencyKey, e.getClass().getSimpleName());
            return DeliveryResult.failed("Owner not reachable (" + e.getClass().getSimpleName() + ")");
        }
    }
}
