package com.fooddelivery.customer.delivery.model;

import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.*;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("delivery_assignments")
@CompoundIndex(name = "driver_assigned", def = "{'driverId':1,'assignedAt':-1}")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryAssignment {
  @Id private String assignmentId;

  @Indexed(unique = true)
  private String orderId;

  @Indexed private String driverId;
  private String restaurantId, customerId, orderNumber, restaurantName;
  private String pickupAddress, deliveryAddress;
  private double pickupLatitude, pickupLongitude, deliveryLatitude, deliveryLongitude;
  private double estimatedDistance;
  private int estimatedDuration, itemCount;
  private String paymentType;
  private BigDecimal codAmount, deliveryFee, driverEarning;
  private boolean cashCollected;
  private Instant cashCollectedAt;
  @Indexed private Status status;
  private Instant assignedAt, acceptedAt, reachedRestaurantAt, pickedUpAt;
  private Instant reachedCustomerAt, deliveredAt, cancelledAt;
  @CreatedDate private Instant createdAt;
  @LastModifiedDate private Instant updatedAt;

  public enum Status {
    ASSIGNED,
    ACCEPTED,
    REJECTED,
    ARRIVED_AT_RESTAURANT,
    PICKED_UP,
    ON_THE_WAY,
    ARRIVED_AT_CUSTOMER,
    DELIVERED,
    CANCELLED
  }
}
