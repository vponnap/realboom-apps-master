package com.rider.admin.webhook.service;

import com.rider.admin.shared.config.RazorpayProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookService {

    private final RazorpayProperties razorpayProperties;

    /** Outcome of checking a webhook's signature. */
    public enum SignatureCheck {
        /** Signature matches the raw body. */
        VALID,
        /** No webhook secret is configured, so nothing can be verified: fail closed. */
        NOT_CONFIGURED,
        /** The signature header is absent or blank. */
        MISSING_SIGNATURE,
        /** The signature does not match the raw body. */
        INVALID
    }

    /**
     * Verifies the HMAC-SHA256 signature (hex) Razorpay attaches to every webhook, over the exact
     * bytes received, comparing in constant time. Fails closed: with no secret configured nothing is accepted.
     */
    public SignatureCheck checkSignature(byte[] rawBody, String signature) {
        String secret = razorpayProperties.getWebhookSecret();
        if (secret == null || secret.isBlank()) {
            log.error("app.razorpay.webhook-secret is not set - rejecting Razorpay webhook");
            return SignatureCheck.NOT_CONFIGURED;
        }
        if (signature == null || signature.isBlank()) {
            return SignatureCheck.MISSING_SIGNATURE;
        }
        byte[] expected = hmacHex(secret, rawBody == null ? new byte[0] : rawBody).getBytes(StandardCharsets.UTF_8);
        byte[] provided = signature.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, provided)) {
            log.warn("Razorpay webhook signature mismatch");
            return SignatureCheck.INVALID;
        }
        return SignatureCheck.VALID;
    }

    /** True only when {@link #checkSignature} returns {@link SignatureCheck#VALID}. */
    public boolean verifySignature(String rawBody, String signature) {
        byte[] bytes = rawBody == null ? new byte[0] : rawBody.getBytes(StandardCharsets.UTF_8);
        return checkSignature(bytes, signature) == SignatureCheck.VALID;
    }

    private static String hmacHex(String secret, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(body));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    /** Dispatches the verified payload to the correct handler based on event type. */
    public void processEvent(Map<String, Object> payload) {
        String event = String.valueOf(payload.get("event"));
        log.info("Razorpay webhook event: {}", event);
        switch (event) {
            case "payment.captured" -> handlePaymentCaptured(payload);
            case "payment.failed"   -> handlePaymentFailed(payload);
            case "refund.created"   -> handleRefundCreated(payload);
            case "order.paid"       -> handleOrderPaid(payload);
            default -> log.debug("Unhandled Razorpay event type: {}", event);
        }
    }

    // ── event handlers ────────────────────────────────────────────────────────

    private void handlePaymentCaptured(Map<String, Object> payload) {
        Map<String, Object> entity = extractEntity(payload, "payment");
        if (entity == null) return;
        String paymentId = str(entity, "id");
        String orderId   = str(entity, "order_id");
        Object amount    = entity.get("amount");
        log.info("Payment captured — paymentId={}, orderId={}, amount={}", paymentId, orderId, amount);
        // gateway-backend already updated the payment record via its own callback.
        // Place downstream actions here (e.g. notify booking service, send receipt).
    }

    private void handlePaymentFailed(Map<String, Object> payload) {
        Map<String, Object> entity = extractEntity(payload, "payment");
        if (entity == null) return;
        String paymentId    = str(entity, "id");
        String orderId      = str(entity, "order_id");
        String errorCode    = str(entity, "error_code");
        String errorDesc    = str(entity, "error_description");
        log.warn("Payment failed — paymentId={}, orderId={}, error=[{}] {}", paymentId, orderId, errorCode, errorDesc);
    }

    private void handleRefundCreated(Map<String, Object> payload) {
        Map<String, Object> entity = extractEntity(payload, "refund");
        if (entity == null) return;
        String refundId  = str(entity, "id");
        String paymentId = str(entity, "payment_id");
        Object amount    = entity.get("amount");
        log.info("Refund created — refundId={}, paymentId={}, amount={}", refundId, paymentId, amount);
    }

    private void handleOrderPaid(Map<String, Object> payload) {
        Map<String, Object> entity = extractEntity(payload, "order");
        if (entity == null) return;
        String orderId = str(entity, "id");
        log.info("Order paid — orderId={}", orderId);
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private Map<String, Object> extractEntity(Map<String, Object> root, String type) {
        try {
            var pl   = (Map<String, Object>) root.get("payload");
            if (pl == null) return null;
            var node = (Map<String, Object>) pl.get(type);
            if (node == null) return null;
            return (Map<String, Object>) node.get("entity");
        } catch (ClassCastException e) {
            log.error("Could not extract '{}' entity from Razorpay payload", type, e);
            return null;
        }
    }

    private String str(Map<String, Object> map, String key) {
        Object val = map.get(key);
        return val == null ? "" : val.toString();
    }
}
