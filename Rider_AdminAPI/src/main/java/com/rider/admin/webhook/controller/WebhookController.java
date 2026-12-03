package com.rider.admin.webhook.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.webhook.service.WebhookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/v1/admin/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final WebhookService webhookService;
    private final ObjectMapper objectMapper;

    /**
     * Razorpay posts signed webhook events here. The body is taken as raw bytes so the HMAC is
     * checked over exactly what was sent, before any JSON parsing. Fails closed: 503 when no webhook
     * secret is configured, 401 for a missing or wrong signature.
     */
    @PostMapping("/razorpay")
    public ResponseEntity<ResponseObject> razorpayWebhook(
            @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
            @RequestBody byte[] rawBody) {

        WebhookService.SignatureCheck check = webhookService.checkSignature(rawBody, signature);
        switch (check) {
            case VALID -> { }
            case NOT_CONFIGURED -> {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(ResponseObject.error("Webhook is not configured", "WEBHOOK_NOT_CONFIGURED"));
            }
            case MISSING_SIGNATURE -> {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(ResponseObject.error("Missing signature", "MISSING_SIGNATURE"));
            }
            default -> {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                        .body(ResponseObject.error("Invalid signature", "INVALID_SIGNATURE"));
            }
        }

        try {
            Map<String, Object> payload = objectMapper.readValue(rawBody, new TypeReference<>() {});
            webhookService.processEvent(payload);
        } catch (Exception e) {
            log.error("Failed to parse Razorpay webhook body: {}", e.getClass().getSimpleName());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(ResponseObject.error("Malformed payload"));
        }

        return ResponseEntity.ok(ResponseObject.success(null, "OK"));
    }

    @PostMapping("/notifications")
    public ResponseEntity<ResponseObject> notificationWebhook(@RequestBody Map<String, Object> payload) {
        log.info("Notification webhook received: {}", payload.get("type"));
        return ResponseEntity.ok(ResponseObject.success(null, "OK"));
    }
}
