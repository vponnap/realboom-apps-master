package com.rider.admin.webhook.service;

import com.rider.admin.shared.config.RazorpayProperties;
import com.rider.admin.webhook.service.WebhookService.SignatureCheck;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** Razorpay webhook signature check (fail closed) and event dispatch tolerance. */
class WebhookServiceTest {

    private static final String SECRET = "whsec";

    private static WebhookService service(String secret) {
        RazorpayProperties p = new RazorpayProperties();
        p.setWebhookSecret(secret);
        return new WebhookService(p);
    }

    private static String sign(String body) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void validSignatureIsAcceptedCaseInsensitivelyAndTrimmed() throws Exception {
        String body = "{\"event\":\"x\"}";
        WebhookService svc = service(SECRET);
        assertThat(svc.checkSignature(body.getBytes(StandardCharsets.UTF_8), sign(body))).isEqualTo(SignatureCheck.VALID);
        assertThat(svc.checkSignature(body.getBytes(StandardCharsets.UTF_8), "  " + sign(body).toUpperCase() + " ")).isEqualTo(SignatureCheck.VALID);
        assertThat(svc.verifySignature(body, sign(body))).isTrue();
    }

    @Test
    void tamperedBodyOrWrongSignatureIsInvalid() throws Exception {
        WebhookService svc = service(SECRET);
        assertThat(svc.checkSignature("tampered".getBytes(StandardCharsets.UTF_8), sign("original"))).isEqualTo(SignatureCheck.INVALID);
        assertThat(svc.verifySignature("body", "deadbeef")).isFalse();
        assertThat(svc.verifySignature(null, "deadbeef")).isFalse();
    }

    @Test
    void missingSignatureAndMissingSecretFailClosed() {
        assertThat(service(SECRET).checkSignature(new byte[0], null)).isEqualTo(SignatureCheck.MISSING_SIGNATURE);
        assertThat(service(SECRET).checkSignature(new byte[0], " ")).isEqualTo(SignatureCheck.MISSING_SIGNATURE);
        assertThat(service(null).checkSignature(new byte[0], "x")).isEqualTo(SignatureCheck.NOT_CONFIGURED);
        assertThat(service(" ").verifySignature("b", "x")).isFalse();
    }

    @Test
    void nullBodyIsTreatedAsEmpty() throws Exception {
        assertThat(service(SECRET).checkSignature(null, sign(""))).isEqualTo(SignatureCheck.VALID);
    }

    private static Map<String, Object> event(String type, String entityKey, Object entity) {
        Map<String, Object> root = new HashMap<>();
        root.put("event", type);
        if (entityKey != null) {
            Map<String, Object> wrapper = new HashMap<>();
            wrapper.put("entity", entity);
            root.put("payload", new HashMap<>(Map.of(entityKey, wrapper)));
        }
        return root;
    }

    @Test
    void everyKnownEventTypeIsHandledWithOrWithoutAnEntity() {
        WebhookService svc = service(SECRET);
        Map<String, Object> entity = Map.of("id", "x", "order_id", "o", "amount", 100, "error_code", "E", "error_description", "d", "payment_id", "p");
        for (String[] pair : new String[][] {{"payment.captured", "payment"}, {"payment.failed", "payment"},
                {"refund.created", "refund"}, {"order.paid", "order"}}) {
            assertThatCode(() -> svc.processEvent(event(pair[0], pair[1], entity))).doesNotThrowAnyException();
            assertThatCode(() -> svc.processEvent(event(pair[0], null, null))).doesNotThrowAnyException();
            assertThatCode(() -> svc.processEvent(event(pair[0], "other", entity))).doesNotThrowAnyException();
        }
    }

    @Test
    void unknownEventsAndMalformedPayloadsNeverThrow() {
        WebhookService svc = service(SECRET);
        assertThatCode(() -> svc.processEvent(event("subscription.charged", null, null))).doesNotThrowAnyException();
        assertThatCode(() -> svc.processEvent(new HashMap<>())).doesNotThrowAnyException();
        Map<String, Object> bad = new HashMap<>();
        bad.put("event", "payment.captured");
        bad.put("payload", "not a map");
        assertThatCode(() -> svc.processEvent(bad)).doesNotThrowAnyException();
    }
}
