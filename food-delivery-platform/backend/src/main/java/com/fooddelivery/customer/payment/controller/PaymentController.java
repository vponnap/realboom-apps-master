package com.fooddelivery.customer.payment.controller;

import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.payment.model.Payment;
import com.fooddelivery.customer.payment.service.PaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class PaymentController {
  private final PaymentService service;

  public PaymentController(PaymentService s) {
    service = s;
  }

  @PostMapping("/payments/create")
  ApiResponse<PaymentService.CreatePaymentResponse> create(
      @RequestHeader("Idempotency-Key") String key,
      @RequestBody PaymentService.CreatePaymentRequest r) {
    return ApiResponse.success("Payment order created", service.create(r, key));
  }

  @PostMapping("/payments/verify")
  ApiResponse<PaymentView> verify(@RequestBody PaymentService.VerifyPaymentRequest r) {
    return ApiResponse.success("Payment verified", PaymentView.of(service.verify(r)));
  }

  @GetMapping("/payments/history")
  ApiResponse<Page<PaymentView>> history(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return ApiResponse.success("Payments loaded", service.history(page, size).map(PaymentView::of));
  }

  @PostMapping("/payments/orders/{orderId}/refund")
  ApiResponse<PaymentView> refund(@PathVariable String orderId) {
    return ApiResponse.success("Payment refunded", PaymentView.of(service.refund(orderId)));
  }

  @PostMapping("/webhooks/razorpay")
  ApiResponse<Void> webhook(
      @RequestBody String body,
      @RequestHeader("X-Razorpay-Signature") String signature,
      @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId) {
    service.webhook(body, signature, eventId);
    return ApiResponse.success("Webhook accepted", null);
  }

  public record PaymentView(
      String paymentId,
      String internalOrderId,
      String razorpayOrderId,
      String razorpayPaymentId,
      String razorpayRefundId,
      BigDecimal amount,
      String currency,
      Payment.PaymentStatus paymentStatus,
      String paymentMethod,
      Instant createdAt,
      Instant updatedAt) {
    static PaymentView of(Payment payment) {
      return new PaymentView(
          payment.getPaymentId(),
          payment.getInternalOrderId(),
          payment.getRazorpayOrderId(),
          payment.getRazorpayPaymentId(),
          payment.getRazorpayRefundId(),
          payment.getAmount(),
          payment.getCurrency(),
          payment.getPaymentStatus(),
          payment.getPaymentMethod(),
          payment.getCreatedAt(),
          payment.getUpdatedAt());
    }
  }
}
