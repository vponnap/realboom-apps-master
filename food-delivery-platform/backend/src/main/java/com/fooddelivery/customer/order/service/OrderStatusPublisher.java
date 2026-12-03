package com.fooddelivery.customer.order.service;

import com.fooddelivery.customer.order.model.Order;
import java.time.Instant;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
public class OrderStatusPublisher {
  private final SimpMessagingTemplate ws;

  public OrderStatusPublisher(SimpMessagingTemplate w) {
    ws = w;
  }

  public void publish(Order o) {
    ws.convertAndSend(
        "/topic/orders/" + o.getOrderId(),
        new StatusEvent(o.getOrderId(), o.getOrderStatus(), o.getPaymentStatus(), Instant.now()));
  }

  public record StatusEvent(
      String orderId,
      Order.OrderStatus orderStatus,
      Order.PaymentStatus paymentStatus,
      Instant timestamp) {}
}
