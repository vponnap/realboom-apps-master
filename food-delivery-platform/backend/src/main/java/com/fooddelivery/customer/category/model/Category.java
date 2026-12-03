package com.fooddelivery.customer.category.model;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("categories")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Category {
  @Id private String categoryId;

  @Indexed(unique = true)
  private String name;

  private String description;
  private String imageUrl;
  @Builder.Default private boolean active = true;
  private int displayOrder;
}
