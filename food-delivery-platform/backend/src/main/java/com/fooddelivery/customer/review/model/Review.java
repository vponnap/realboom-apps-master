package com.fooddelivery.customer.review.model;

import java.time.Instant;
import java.util.List;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("reviews")
@CompoundIndex(
    name = "customer_order_food",
    def = "{'customerId':1,'orderId':1,'foodItemId':1}",
    unique = true)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Review {
  @Id private String reviewId;
  private String customerId;
  private String orderId;
  private String restaurantId;
  private String foodItemId;
  private int rating;
  private String comment;
  private List<String> images;
  @Builder.Default private String status = "VISIBLE";
  @CreatedDate private Instant createdAt;
}
