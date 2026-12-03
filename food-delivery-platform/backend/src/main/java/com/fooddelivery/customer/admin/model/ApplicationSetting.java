package com.fooddelivery.customer.admin.model;

import java.time.Instant;
import java.util.Map;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("application_settings")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApplicationSetting {
  @Id private String applicationSettingId;
  private String key;
  private String description;
  private Map<String, Object> value;
  @LastModifiedDate private Instant updatedAt;
}
