package com.fooddelivery.customer.admin.model;

import java.time.Instant;
import java.util.Map;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("admin_audit_logs")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminAuditLog {
  @Id private String auditId;
  private String adminId;
  private String action;
  private String module;
  private String entityId;
  private Map<String, Object> oldValue;
  private Map<String, Object> newValue;
  private String ipAddress;
  @CreatedDate private Instant createdAt;
}
