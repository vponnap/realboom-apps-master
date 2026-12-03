package com.fooddelivery.customer.admin.model;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("delivery_partners")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryPartner {
  @Id private String deliveryPartnerId;
  private String name;

  @Indexed(unique = true)
  private String mobile;

  private String email;
  private String password;
  private String vehicleNumber;
  private String vehicleType;
  @Builder.Default private String status = "ACTIVE";
  @Builder.Default private String availability = "AVAILABLE";
  private double rating;
  private Double currentLatitude;
  private Double currentLongitude;
  private String currentOrderId;
  @CreatedDate private Instant createdAt;
  @LastModifiedDate private Instant updatedAt;
}
