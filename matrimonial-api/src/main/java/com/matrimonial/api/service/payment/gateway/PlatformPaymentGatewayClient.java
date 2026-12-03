package com.matrimonial.api.service.payment.gateway;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.util.ServiceCallConstants;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.matrimonial.api.domain.DomainEnums;
import com.railcab.resilient.Idempotency;
import com.railcab.resilient.ResilientCaller;
import org.springframework.web.reactive.function.client.WebClient;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Takes and returns money through Rider_PaymentService, which owns gateways, payment records, receipts and refunds. This
 * app sends only what it is charging for ({@code sourceService} / {@code sourceReference} point back at its own
 * transaction); the payment service keeps payment data only. Creating a session carries the transaction id as its
 * idempotency key, so a repeated call returns the same payment instead of charging twice, and is retried safely.
 */
class PlatformPaymentGatewayClient implements PaymentGatewayClient {

    /** Kept for callers and tests that read it here; the value lives in {@link ServiceCallConstants}. */
    static final String SOURCE_SERVICE = ServiceCallConstants.SERVICE_NAME;

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PaymentView(String paymentId, String status, Map<String, Object> razorpayOrder, Map<String, Object> gatewaySession) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Envelope(PaymentView object) {
    }

    private final DomainEnums.PaymentGatewayType gateway;
    private final WebClient webClient;
    private final ResilientCaller caller;

    PlatformPaymentGatewayClient(DomainEnums.PaymentGatewayType gateway, WebClient webClient, ResilientCaller caller) {
        this.gateway = gateway;
        this.webClient = webClient;
        this.caller = caller;
    }

    @Override
    public DomainEnums.PaymentGatewayType getGatewayType() {
        return gateway;
    }

    @Override
    public PaymentSessionResult createPaymentSession(BigDecimal amount, String currency, String description, String correlationId, PaymentCustomerInfo customer) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("customerId", customer.userId());
        body.put("amount", Money.of(amount, currency));
        body.put("method", PaymentGatewayConstants.METHOD_RAZORPAY);
        body.put("gateway", gateway.name());
        body.put("idempotencyKey", SOURCE_SERVICE + PaymentGatewayConstants.KEY_SEPARATOR + correlationId);
        body.put("customerName", customer.fullName());
        body.put("customerEmail", customer.email());
        body.put("sourceService", SOURCE_SERVICE);
        body.put("sourceReference", correlationId);
        PaymentView payment = view(caller.callBlocking(() -> webClient.post().uri(PaymentGatewayConstants.PAYMENTS_PATH).bodyValue(body)
                .retrieve().bodyToMono(Envelope.class), Idempotency.SAFE));
        return new PaymentSessionResult(payment.paymentId(), PaymentServiceMapping.redirectUrl(payment.gatewaySession()),
                PaymentServiceMapping.formFields(payment.gatewaySession()), PaymentServiceMapping.clientParams(payment.razorpayOrder()));
    }

    @Override
    public DomainEnums.PaymentStatus fetchPaymentStatus(String gatewayReference) {
        // Reconcile first so a payment the customer just completed is not waiting on a webhook that may never come.
        PaymentView payment = view(caller.callBlocking(() -> webClient.post().uri(PaymentGatewayConstants.PAYMENTS_PATH + PaymentGatewayConstants.RECONCILE_PATH_SUFFIX, gatewayReference)
                .retrieve().bodyToMono(Envelope.class), Idempotency.SAFE));
        return PaymentServiceMapping.status(payment.status());
    }

    @Override
    public RefundResult refund(String gatewayReference, BigDecimal amount, String currency, String reason) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("amount", Money.of(amount, currency));
        body.put("reason", reason);
        String key = SOURCE_SERVICE + PaymentGatewayConstants.KEY_SEPARATOR + PaymentGatewayConstants.REFUND_KEY_PART + PaymentGatewayConstants.KEY_SEPARATOR + gatewayReference
                + PaymentGatewayConstants.KEY_SEPARATOR + amount.toPlainString();
        PaymentView payment = view(caller.callBlocking(() -> webClient.post().uri(PaymentGatewayConstants.PAYMENTS_PATH + PaymentGatewayConstants.REFUND_PATH_SUFFIX, gatewayReference)
                .header(ServiceCallConstants.IDEMPOTENCY_KEY_HEADER, key).bodyValue(body).retrieve().bodyToMono(Envelope.class), Idempotency.SAFE));
        String status = payment.status() == null ? "" : payment.status();
        return status.equals(PaymentGatewayConstants.STATUS_REFUNDED) || status.equals(PaymentGatewayConstants.STATUS_PARTIALLY_REFUNDED)
                ? RefundResult.succeeded(gatewayReference) : RefundResult.pending(gatewayReference);
    }

    private static PaymentView view(Envelope envelope) {
        if (envelope == null || envelope.object() == null || envelope.object().paymentId() == null) {
            throw new IllegalStateException("Payment service returned no payment");
        }
        return envelope.object();
    }
}
