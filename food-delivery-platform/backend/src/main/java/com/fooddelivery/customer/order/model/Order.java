package com.fooddelivery.customer.order.model;

import com.fooddelivery.customer.cart.dto.CartDtos.CartItemView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("orders")
@CompoundIndex(name = "customer_created", def = "{'customerId':1,'createdAt':-1}")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Order {
  @Id private String orderId;
  private String orderNumber;
  private String customerId;
  private String restaurantId;
  private String addressId;
  private List<CartItemView> items;
  private BigDecimal subtotal, tax, deliveryFee, packingCharge, platformFee, discount, totalAmount;
  private String couponCode;
  private String paymentId;
  private PaymentStatus paymentStatus;
  private OrderStatus orderStatus;
  private String specialInstructions;
  private String idempotencyKey;
  private String checkoutSessionId;
  @CreatedDate private Instant createdAt;
  @LastModifiedDate private Instant updatedAt;

  public enum PaymentStatus {
    PENDING,
    SUCCESS,
    FAILED,
    REFUNDED
  }

  public enum OrderStatus {
    PAYMENT_PENDING,
    PLACED,
    CONFIRMED,
    PREPARING,
    READY_FOR_PICKUP,
    PICKED_UP,
    OUT_FOR_DELIVERY,
    DELIVERED,
    CANCELLED,
    REFUND_PENDING,
    REFUNDED
  }
}
