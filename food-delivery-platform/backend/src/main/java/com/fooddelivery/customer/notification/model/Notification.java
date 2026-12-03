package com.fooddelivery.customer.notification.model;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("notifications")
@CompoundIndex(name = "customer_created", def = "{'customerId':1,'createdAt':-1}")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Notification {
  @Id private String notificationId;
  private String customerId;
  private String title;
  private String message;
  private String type;
  private String referenceId;
  private boolean read;
  @CreatedDate private Instant createdAt;
}
