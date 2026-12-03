package com.fooddelivery.customer.payment.model;

import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("payments")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Payment {
  @Id private String paymentId;
  @Indexed private String customerId;

  @Indexed(unique = true)
  private String internalOrderId;

  @Indexed(unique = true, sparse = true)
  private String razorpayOrderId;

  private String razorpayPaymentId;
  private BigDecimal amount;
  private String currency;
  private PaymentStatus paymentStatus;
  private String paymentMethod;
  private String idempotencyKey;
  private String razorpayRefundId;
  @CreatedDate private Instant createdAt;
  @LastModifiedDate private Instant updatedAt;

  public enum PaymentStatus {
    CREATED,
    PENDING,
    SUCCESS,
    FAILED,
    REFUNDED
  }
}
