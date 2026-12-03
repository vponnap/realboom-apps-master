package com.fooddelivery.customer.coupon.model;

import java.math.BigDecimal;
import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("coupons")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Coupon {
  @Id private String couponId;

  @Indexed(unique = true)
  private String code;

  private String description;
  private DiscountType discountType;
  private BigDecimal discountValue;
  private BigDecimal minimumOrder;
  private BigDecimal maximumDiscount;
  private Instant startDate;
  private Instant expiryDate;
  private long usageLimit;
  private int perCustomerLimit;
  private String restaurantId;
  @Builder.Default private boolean active = true;

  public enum DiscountType {
    PERCENTAGE,
    FLAT
  }
}
