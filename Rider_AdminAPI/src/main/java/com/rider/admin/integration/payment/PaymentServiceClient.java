package com.rider.admin.integration.payment;


import com.rider.admin.shared.money.Money;
import com.rider.admin.integration.IntegrationConstants;
import com.fasterxml.jackson.databind.JsonNode;
import com.railcab.resilient.ResilientCaller;
import com.rider.admin.integration.InternalApiErrors;
import com.rider.admin.integration.resilience.DownstreamDefaults;
import com.rider.admin.integration.resilience.ResilientCallers;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.HashMap;
import java.util.Map;

/**
 * Rider_PaymentService's service-authenticated admin API (/api/v1/internal/admin/payments). Uses
 * the paymentServiceWebClient bean, which sends X-Rider-Service-Token -- /api/v1/internal/**
 * rejects requests without it. Responses are raw JSON (not wrapped in a ResponseObject).
 *
 * <p>Reads are retried on transient failure. A refund is sent with an {@code Idempotency-Key} that
 * PaymentService honours (same key + same payment returns the original refund), so it is the one
 * write that may be retried; reconcile is never retried.
 */
@Component
public class PaymentServiceClient {

    /** Kept for existing callers and tests; the value lives in {@link IntegrationConstants}. */
    public static final String IDEMPOTENCY_KEY_HEADER = IntegrationConstants.IDEMPOTENCY_KEY_HEADER;

    private final WebClient webClient;
    private final ResilientCaller caller;

    public PaymentServiceClient(@Qualifier("paymentServiceWebClient") WebClient webClient, ResilientCallers callers) {
        this.webClient = webClient;
        this.caller = callers.get(DownstreamDefaults.PAYMENT);
    }

    /** One page of payments; null parameter values are not sent. */
    public JsonNode list(Map<String, Object> parameters) {
        return InternalApiErrors.get(IntegrationConstants.PAYMENT_SERVICE, caller, () -> webClient.get().uri(builder -> {
            builder.path(IntegrationConstants.PAYMENTS_PATH);
            parameters.forEach((key, value) -> { if (value != null) builder.queryParam(key, value); });
            return builder.build();
        }).retrieve().bodyToMono(JsonNode.class));
    }

    public JsonNode get(String paymentId) {
        return InternalApiErrors.get(IntegrationConstants.PAYMENT_SERVICE, caller, () -> webClient.get().uri(IntegrationConstants.PAYMENTS_PATH + "/{id}", paymentId)
                .retrieve().bodyToMono(JsonNode.class));
    }

    /** The payment's recorded lifecycle, oldest step first (a JSON array). */
    public JsonNode transitions(String paymentId) {
        return InternalApiErrors.get(IntegrationConstants.PAYMENT_SERVICE, caller, () -> webClient.get().uri(IntegrationConstants.PAYMENTS_PATH + "/{id}/transitions", paymentId)
                .retrieve().bodyToMono(JsonNode.class));
    }

    /** Asks the payment gateway for the live outcome of a still-pending payment and applies it. Not retried. */
    public JsonNode reconcile(String paymentId) {
        return InternalApiErrors.post(IntegrationConstants.PAYMENT_SERVICE, caller, () -> webClient.post().uri(IntegrationConstants.PAYMENTS_PATH + "/{id}/reconcile", paymentId)
                .retrieve().bodyToMono(JsonNode.class));
    }

    public JsonNode summary(String from, String to) {
        return InternalApiErrors.get(IntegrationConstants.PAYMENT_SERVICE, caller, () -> webClient.get().uri(builder -> {
            builder.path(IntegrationConstants.PAYMENTS_PATH + "/summary");
            if (from != null) builder.queryParam("from", from);
            if (to != null) builder.queryParam("to", to);
            return builder.build();
        }).retrieve().bodyToMono(JsonNode.class));
    }

    /**
     * {@code amount} null means a full refund. {@code idempotencyKey} must be generated once per admin
     * action and reused for every repeat of that action; it is what makes the retry below safe.
     */
    public JsonNode refund(String paymentId, Money amount, String reason, String adminUserId, String idempotencyKey) {
        Map<String, Object> body = new HashMap<>();
        if (amount != null) body.put("amount", amount);
        if (reason != null) body.put("reason", reason);
        body.put("adminUserId", adminUserId);
        return InternalApiErrors.postIdempotent(IntegrationConstants.PAYMENT_SERVICE, caller, () -> webClient.post().uri(IntegrationConstants.PAYMENTS_PATH + "/{id}/refund", paymentId)
                .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey)
                .bodyValue(body).retrieve().bodyToMono(JsonNode.class));
    }
}
