package com.fooddelivery.customer.payment.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.customer.cart.service.CartService;
import com.fooddelivery.customer.coupon.repository.CouponRepository;
import com.fooddelivery.customer.coupon.service.CouponUsageService;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.kafka.DomainEventPublisher;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.order.repository.OrderRepository;
import com.fooddelivery.customer.order.service.*;
import com.fooddelivery.customer.payment.model.Payment;
import com.fooddelivery.customer.payment.model.PaymentWebhookEvent;
import com.fooddelivery.customer.payment.repository.PaymentRepository;
import com.fooddelivery.customer.payment.repository.PaymentWebhookEventRepository;
import com.fooddelivery.customer.security.CurrentCustomer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class PaymentService {
  private final PaymentRepository payments;
  private final OrderRepository orders;
  private final CurrentCustomer current;
  private final RazorpayClient razorpay;
  private final OrderStatusPublisher publisher;
  private final CartService cart;
  private final DomainEventPublisher events;
  private final PaymentWebhookEventRepository webhookEvents;
  private final ObjectMapper json;
  private final String secret, webhookSecret, keyId;
  private final CouponRepository coupons;
  private final CouponUsageService couponUsages;

  public PaymentService(
      PaymentRepository p,
      OrderRepository o,
      CurrentCustomer c,
      RazorpayClient r,
      OrderStatusPublisher pub,
      CartService cart,
      DomainEventPublisher events,
      PaymentWebhookEventRepository webhookEvents,
      ObjectMapper json,
      CouponRepository coupons,
      CouponUsageService couponUsages,
      @Value("${app.razorpay.webhook-secret}") String ws) {
    payments = p;
    orders = o;
    current = c;
    razorpay = r;
    publisher = pub;
    this.cart = cart;
    this.events = events;
    this.webhookEvents = webhookEvents;
    this.json = json;
    this.coupons = coupons;
    this.couponUsages = couponUsages;
    keyId = RazorpayClient.TEST_KEY_ID;
    secret = RazorpayClient.TEST_KEY_SECRET;
    webhookSecret = ws;
  }

  public CreatePaymentResponse create(CreatePaymentRequest req, String key) {
    Order order =
        orders
            .findByOrderIdAndCustomerId(req.internalOrderId(), current.id())
            .orElseThrow(
                () ->
                    new BusinessException(
                        "ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND));
    Payment existing = payments.findByInternalOrderId(order.getOrderId()).orElse(null);
    if (existing != null) return response(existing, razorpayKey());
    var provider = razorpay.create(order.getOrderNumber(), order.getTotalAmount());
    Payment p =
        payments.save(
            Payment.builder()
                .customerId(current.id())
                .internalOrderId(order.getOrderId())
                .razorpayOrderId(provider.id())
                .amount(order.getTotalAmount())
                .currency(provider.currency())
                .paymentStatus(Payment.PaymentStatus.CREATED)
                .idempotencyKey(key)
                .build());
    order.setPaymentId(p.getPaymentId());
    orders.save(order);
    return response(p, provider.keyId());
  }

  public Payment verify(VerifyPaymentRequest req) {
    Payment p =
        payments
            .findByRazorpayOrderId(req.razorpayOrderId())
            .orElseThrow(
                () ->
                    new BusinessException(
                        "PAYMENT_NOT_FOUND", "Payment not found", HttpStatus.NOT_FOUND));
    if (p.getPaymentStatus() == Payment.PaymentStatus.SUCCESS) return p;
    if (!secureEquals(
        hmac(p.getRazorpayOrderId() + "|" + req.razorpayPaymentId(), secret),
        req.razorpaySignature()))
      throw new BusinessException(
          "PAYMENT_SIGNATURE_INVALID",
          "Payment signature verification failed",
          HttpStatus.BAD_REQUEST);
    return markSuccessful(p, req.razorpayPaymentId(), true);
  }

  public void webhook(String body, String signature, String eventId) {
    if (webhookSecret.isBlank() || !secureEquals(hmac(body, webhookSecret), signature))
      throw new BusinessException(
          "WEBHOOK_SIGNATURE_INVALID", "Invalid webhook signature", HttpStatus.BAD_REQUEST);
    String durableId = eventId == null || eventId.isBlank() ? hmac(body, webhookSecret) : eventId;
    if (webhookEvents.existsById(durableId)) return;
    try {
      JsonNode root = json.readTree(body);
      String type = root.path("event").asText();
      JsonNode entity = root.path("payload").path("payment").path("entity");
      String providerOrderId = entity.path("order_id").asText();
      String providerPaymentId = entity.path("id").asText();
      Payment payment = payments.findByRazorpayOrderId(providerOrderId).orElse(null);
      if (payment != null && ("payment.captured".equals(type) || "order.paid".equals(type))) {
        markSuccessful(payment, providerPaymentId, false);
      } else if (payment != null
          && "payment.failed".equals(type)
          && payment.getPaymentStatus() != Payment.PaymentStatus.SUCCESS) {
        payment.setRazorpayPaymentId(providerPaymentId);
        payment.setPaymentStatus(Payment.PaymentStatus.FAILED);
        payments.save(payment);
        orders
            .findById(payment.getInternalOrderId())
            .ifPresent(
                order -> {
                  order.setPaymentStatus(Order.PaymentStatus.FAILED);
                  orders.save(order);
                });
      }
      webhookEvents.save(
          PaymentWebhookEvent.builder()
              .eventId(durableId)
              .eventType(type)
              .razorpayOrderId(providerOrderId)
              .razorpayPaymentId(providerPaymentId)
              .processedAt(Instant.now())
              .build());
    } catch (java.io.IOException exception) {
      throw new BusinessException(
          "WEBHOOK_PAYLOAD_INVALID", "Invalid webhook payload", HttpStatus.BAD_REQUEST);
    }
  }

  private Payment markSuccessful(Payment payment, String providerPaymentId, boolean clearCart) {
    if (payment.getPaymentStatus() == Payment.PaymentStatus.SUCCESS) return payment;
    payment.setRazorpayPaymentId(providerPaymentId);
    payment.setPaymentStatus(Payment.PaymentStatus.SUCCESS);
    Payment saved = payments.save(payment);
    Order order = orders.findById(saved.getInternalOrderId()).orElseThrow();
    order.setPaymentStatus(Order.PaymentStatus.SUCCESS);
    order.setOrderStatus(Order.OrderStatus.PLACED);
    orders.save(order);
    if (clearCart) cart.clear();
    publisher.publish(order);
    events.paymentSucceeded(saved.getCustomerId(), order.getOrderId(), saved.getPaymentId());
    if (order.getCouponCode() != null) {
      coupons
          .findByCodeIgnoreCaseAndActiveTrue(order.getCouponCode())
          .ifPresent(coupon -> couponUsages.record(coupon, order));
    }
    return saved;
  }

  public Payment refund(String orderId) {
    Order order =
        orders
            .findByOrderIdAndCustomerId(orderId, current.id())
            .orElseThrow(
                () ->
                    new BusinessException(
                        "ORDER_NOT_FOUND", "Order not found", HttpStatus.NOT_FOUND));
    Payment payment =
        payments
            .findByInternalOrderId(orderId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        "PAYMENT_NOT_FOUND", "Payment not found", HttpStatus.NOT_FOUND));
    if (payment.getPaymentStatus() == Payment.PaymentStatus.REFUNDED) return payment;
    if (payment.getPaymentStatus() != Payment.PaymentStatus.SUCCESS)
      throw new BusinessException(
          "PAYMENT_NOT_REFUNDABLE", "Payment cannot be refunded", HttpStatus.CONFLICT);
    payment.setRazorpayRefundId(
        razorpay.refund(payment.getRazorpayPaymentId(), payment.getAmount()));
    payment.setPaymentStatus(Payment.PaymentStatus.REFUNDED);
    order.setPaymentStatus(Order.PaymentStatus.REFUNDED);
    order.setOrderStatus(Order.OrderStatus.REFUNDED);
    orders.save(order);
    return payments.save(payment);
  }

  public Page<Payment> history(int page, int size) {
    return payments.findByCustomerIdOrderByCreatedAtDesc(
        current.id(), PageRequest.of(page, Math.min(size, 50)));
  }

  private CreatePaymentResponse response(Payment p, String key) {
    return new CreatePaymentResponse(
        p.getPaymentId(),
        p.getInternalOrderId(),
        p.getRazorpayOrderId(),
        p.getAmount().movePointRight(2).longValue(),
        p.getCurrency(),
        key);
  }

  private String razorpayKey() {
    return keyId;
  }

  private static String hmac(String data, String key) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  private static boolean secureEquals(String a, String b) {
    return a != null
        && b != null
        && MessageDigest.isEqual(
            a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
  }

  public record CreatePaymentRequest(String internalOrderId) {}

  public record CreatePaymentResponse(
      String paymentId,
      String internalOrderId,
      String razorpayOrderId,
      long amount,
      String currency,
      String keyId) {}

  public record VerifyPaymentRequest(
      String razorpayPaymentId, String razorpayOrderId, String razorpaySignature) {}
}
