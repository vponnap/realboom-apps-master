package com.fooddelivery.customer.delivery.model;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("delivery_tracking")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryTracking {
  @Id private String trackingId;

  @Indexed(unique = true)
  private String orderId;

  private String customerId;
  private String deliveryPartnerId;
  private String deliveryPartnerName;
  private String deliveryPartnerMobile;
  private String deliveryPartnerPhoto;
  private String vehicleNumber;
  private double deliveryPartnerRating;
  private double latitude;
  private double longitude;
  private DeliveryState state;
  private Instant assignedAt;
  @LastModifiedDate private Instant updatedAt;

  public enum DeliveryState {
    UNASSIGNED,
    ASSIGNED,
    AT_RESTAURANT,
    PICKED_UP,
    OUT_FOR_DELIVERY,
    DELIVERED
  }
}
