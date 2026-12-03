package com.fooddelivery.customer.admin.model;

import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("refunds")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Refund {
  @Id private String refundId;

  @Indexed(unique = true)
  private String paymentId;

  private String orderId;
  private String customerId;
  private String razorpayRefundId;
  private BigDecimal amount;
  private String reason;
  @Builder.Default private String status = "COMPLETED";
  @CreatedDate private Instant createdAt;
  @LastModifiedDate private Instant updatedAt;
}
