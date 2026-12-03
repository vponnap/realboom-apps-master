package com.fooddelivery.customer.payment.model;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("payment_webhook_events")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentWebhookEvent {
  @Id private String eventId;
  private String eventType;
  private String razorpayOrderId;
  private String razorpayPaymentId;

  @Indexed(expireAfterSeconds = 2592000)
  private Instant processedAt;
}
