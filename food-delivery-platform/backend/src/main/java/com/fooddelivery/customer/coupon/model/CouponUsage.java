package com.fooddelivery.customer.coupon.model;

import java.time.Instant;
import lombok.*;
import org.springframework.data.annotation.*;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

@Document("coupon_usages")
@CompoundIndex(name = "coupon_customer", def = "{'couponId':1,'customerId':1}")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CouponUsage {
  @Id private String usageId;
  private String couponId;
  private String couponCode;
  private String customerId;
  private String orderId;
  @CreatedDate private Instant usedAt;
}
