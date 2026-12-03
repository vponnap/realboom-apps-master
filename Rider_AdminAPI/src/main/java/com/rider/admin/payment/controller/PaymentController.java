package com.rider.admin.payment.controller;

import com.rider.admin.integration.IntegrationConstants;
import com.rider.admin.payment.service.PaymentAdminService;
import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.shared.money.Money;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin payments, backed by Rider_PaymentService. Reached by the AdminWeb as
 * {@code /api/admin/payment/...} (the gateway maps that onto {@code /api/v1/admin/payment/...}).
 */
@RestController
@RequestMapping("/api/v1/admin/payment")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentAdminService paymentAdminService;

    /** Body of POST /getall. All fields are optional. */
    public record ListRequest(Integer page, Integer size, String status, String gateway, String userId,
                              String fromDate, String toDate) {
    }

    /** Body of POST /refund; a null amount refunds the whole payment. */
    public record RefundRequest(String transactionId, Money amount, String reason, String idempotencyKey) {
    }

    @PostMapping("/getall")
    public ResponseEntity<ResponseObject> getAll(@RequestBody(required = false) ListRequest request) {
        ListRequest r = request != null ? request : new ListRequest(null, null, null, null, null, null, null);
        return ResponseEntity.ok(ResponseObject.success(paymentAdminService.list(
                r.status(), r.userId(), r.gateway(), r.fromDate(), r.toDate(),
                r.page() != null ? r.page() : 0, r.size() != null ? r.size() : 20)));
    }

    @GetMapping("/dashboard/summary")
    public ResponseEntity<ResponseObject> summary() {
        return ResponseEntity.ok(ResponseObject.success(paymentAdminService.summary()));
    }

    /** One payment by its payment id. */
    @GetMapping("/inq")
    public ResponseEntity<ResponseObject> inquiry(@RequestParam("id") String id) {
        return ResponseEntity.ok(ResponseObject.success(paymentAdminService.get(id)));
    }

    /** The payment's lifecycle, oldest step first. */
    @GetMapping("/transitions/{paymentId}")
    public ResponseEntity<ResponseObject> transitions(@PathVariable String paymentId) {
        return ResponseEntity.ok(ResponseObject.success(paymentAdminService.transitions(paymentId)));
    }

    /** Body of POST /check-status. */
    public record CheckStatusRequest(String paymentId) {
    }

    /** Asks the payment gateway for the live status of a still-pending payment and applies it. */
    @PostMapping("/check-status")
    public ResponseEntity<ResponseObject> checkStatus(@RequestBody CheckStatusRequest request,
                                                       @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(paymentAdminService.checkStatus(request.paymentId(), auth)));
    }

    @PostMapping("/refund")
    public ResponseEntity<ResponseObject> refund(@RequestBody RefundRequest request,
                                                  @org.springframework.web.bind.annotation.RequestHeader(value = IntegrationConstants.IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKeyHeader,
                                                  @AuthenticationPrincipal AuthContext auth) {
        return ResponseEntity.ok(ResponseObject.success(paymentAdminService.refund(
                request.transactionId(), request.amount(), request.reason(),
                idempotencyKeyHeader != null && !idempotencyKeyHeader.isBlank() ? idempotencyKeyHeader : request.idempotencyKey(), auth)));
    }
}
