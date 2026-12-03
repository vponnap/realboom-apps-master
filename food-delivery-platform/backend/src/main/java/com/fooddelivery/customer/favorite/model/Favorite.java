package com.fooddelivery.customer.favorite.model;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("favorites")
@CompoundIndex(
    name = "unique_favorite",
    def = "{'customerId':1,'targetId':1,'type':1}",
    unique = true)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Favorite {
  @Id private String favoriteId;
  private String customerId;
  private String targetId;
  private FavoriteType type;
  @CreatedDate private Instant createdAt;

  public enum FavoriteType {
    RESTAURANT,
    FOOD
  }
}
