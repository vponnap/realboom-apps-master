package com.fooddelivery.customer.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.customer.cart.service.CartService;
import com.fooddelivery.customer.coupon.repository.CouponRepository;
import com.fooddelivery.customer.coupon.service.CouponUsageService;
import com.fooddelivery.customer.kafka.DomainEventPublisher;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.order.repository.OrderRepository;
import com.fooddelivery.customer.order.service.OrderStatusPublisher;
import com.fooddelivery.customer.payment.model.Payment;
import com.fooddelivery.customer.payment.repository.PaymentRepository;
import com.fooddelivery.customer.payment.repository.PaymentWebhookEventRepository;
import com.fooddelivery.customer.security.CurrentCustomer;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {
  @Mock PaymentRepository payments;
  @Mock OrderRepository orders;
  @Mock CurrentCustomer current;
  @Mock RazorpayClient razorpay;
  @Mock OrderStatusPublisher statusPublisher;
  @Mock CartService cart;
  @Mock DomainEventPublisher events;
  @Mock PaymentWebhookEventRepository webhookEvents;
  @Mock CouponRepository coupons;
  @Mock CouponUsageService couponUsages;
  private PaymentService service;

  @BeforeEach
  void setUp() {
    service =
        new PaymentService(
            payments,
            orders,
            current,
            razorpay,
            statusPublisher,
            cart,
            events,
            webhookEvents,
            new ObjectMapper(),
            coupons,
            couponUsages,
            "webhook-secret");
  }

  @Test
  void duplicatePaymentCreationReturnsExistingProviderOrder() {
    Order order =
        Order.builder()
            .orderId("order-1")
            .orderNumber("FD1")
            .customerId("customer-1")
            .totalAmount(new BigDecimal("299.50"))
            .build();
    Payment payment =
        Payment.builder()
            .paymentId("payment-1")
            .customerId("customer-1")
            .internalOrderId("order-1")
            .razorpayOrderId("order_provider_1")
            .amount(new BigDecimal("299.50"))
            .currency("INR")
            .paymentStatus(Payment.PaymentStatus.CREATED)
            .build();
    when(current.id()).thenReturn("customer-1");
    when(orders.findByOrderIdAndCustomerId("order-1", "customer-1")).thenReturn(Optional.of(order));
    when(payments.findByInternalOrderId("order-1")).thenReturn(Optional.of(payment));

    PaymentService.CreatePaymentResponse response =
        service.create(new PaymentService.CreatePaymentRequest("order-1"), "same-key");

    assertEquals("order_provider_1", response.razorpayOrderId());
    assertEquals(RazorpayClient.TEST_KEY_ID, response.keyId());
    verifyNoInteractions(razorpay);
    verify(payments, never()).save(any());
  }

  @Test
  void refundIsIdempotentWhenAlreadyRefunded() {
    Order order = Order.builder().orderId("order-1").customerId("customer-1").build();
    Payment payment =
        Payment.builder()
            .internalOrderId("order-1")
            .paymentStatus(Payment.PaymentStatus.REFUNDED)
            .build();
    when(current.id()).thenReturn("customer-1");
    when(orders.findByOrderIdAndCustomerId("order-1", "customer-1")).thenReturn(Optional.of(order));
    when(payments.findByInternalOrderId("order-1")).thenReturn(Optional.of(payment));

    Payment result = service.refund("order-1");

    assertEquals(Payment.PaymentStatus.REFUNDED, result.getPaymentStatus());
    verifyNoInteractions(razorpay);
  }
}
