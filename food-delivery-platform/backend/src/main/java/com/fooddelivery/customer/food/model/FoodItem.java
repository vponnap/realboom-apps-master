package com.fooddelivery.customer.food.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.*;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("food_items")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@CompoundIndexes({
  @CompoundIndex(name = "restaurant_category", def = "{'restaurantId':1,'categoryId':1}"),
  @CompoundIndex(name = "food_name", def = "{'name':1}")
})
public class FoodItem {
  @Id private String foodItemId;
  @Indexed private String restaurantId;
  @Indexed private String categoryId;
  private String name;
  private String description;
  private String imageUrl;
  private FoodType foodType;
  private BigDecimal price;
  private BigDecimal discountPrice;
  private double rating;
  private long totalRatings;
  @Builder.Default private boolean available = true;
  private boolean recommended;
  private boolean bestseller;
  private boolean customizable;
  private int preparationTime;
  private List<Variant> variants;
  private List<Addon> addons;
  @CreatedDate private Instant createdAt;
  @LastModifiedDate private Instant updatedAt;

  public record Variant(String name, BigDecimal price) {}

  public record Addon(String name, BigDecimal price) {}

  public BigDecimal effectivePrice() {
    return discountPrice != null && discountPrice.signum() > 0 ? discountPrice : price;
  }
}
