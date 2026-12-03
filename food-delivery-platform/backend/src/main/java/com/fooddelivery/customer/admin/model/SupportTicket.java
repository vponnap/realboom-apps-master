package com.fooddelivery.customer.admin.model;

import java.time.Instant;
import java.util.List;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("support_tickets")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SupportTicket {
  @Id private String ticketId;
  private String customerId;
  private String orderId;
  private String subject;
  private String description;
  @Builder.Default private String status = "OPEN";
  @Builder.Default private String priority = "MEDIUM";
  private String assignedAdminId;
  private List<String> replies;
  @CreatedDate private Instant createdAt;
  @LastModifiedDate private Instant updatedAt;
}
