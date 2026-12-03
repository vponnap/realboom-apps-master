package com.fooddelivery.customer.coupon.service;

import com.fooddelivery.customer.coupon.model.*;
import com.fooddelivery.customer.coupon.repository.CouponUsageRepository;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.order.model.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class CouponUsageService {
  private final CouponUsageRepository usages;

  public CouponUsageService(CouponUsageRepository usages) {
    this.usages = usages;
  }

  public void validate(Coupon coupon, String customerId) {
    if (coupon.getUsageLimit() > 0
        && usages.countByCouponId(coupon.getCouponId()) >= coupon.getUsageLimit())
      throw exhausted();
    if (coupon.getPerCustomerLimit() > 0
        && usages.countByCouponIdAndCustomerId(coupon.getCouponId(), customerId)
            >= coupon.getPerCustomerLimit()) throw exhausted();
  }

  public void record(Coupon coupon, Order order) {
    if (coupon == null || usages.existsByOrderId(order.getOrderId())) return;
    validate(coupon, order.getCustomerId());
    usages.save(
        CouponUsage.builder()
            .couponId(coupon.getCouponId())
            .couponCode(coupon.getCode())
            .customerId(order.getCustomerId())
            .orderId(order.getOrderId())
            .build());
  }

  private BusinessException exhausted() {
    return new BusinessException(
        "COUPON_USAGE_LIMIT_REACHED", "Coupon usage limit has been reached", HttpStatus.CONFLICT);
  }
}
