package com.fooddelivery.customer.coupon.repository;

import com.fooddelivery.customer.coupon.model.CouponUsage;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface CouponUsageRepository extends MongoRepository<CouponUsage, String> {
  long countByCouponId(String couponId);

  long countByCouponIdAndCustomerId(String couponId, String customerId);

  boolean existsByOrderId(String orderId);
}
