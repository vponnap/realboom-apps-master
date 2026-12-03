package com.fooddelivery.customer.admin.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("offers")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Offer {
  @Id private String offerId;
  private String title;
  private String description;
  private String offerType;
  private String discountType;
  private BigDecimal discountValue;
  private BigDecimal minimumOrder;
  private BigDecimal maximumDiscount;
  private List<String> restaurantIds;
  private List<String> categoryIds;
  private Instant startDate;
  private Instant endDate;
  @Builder.Default private boolean active = true;
}
