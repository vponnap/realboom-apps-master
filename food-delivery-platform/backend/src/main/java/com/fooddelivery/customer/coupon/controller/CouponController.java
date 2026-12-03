package com.fooddelivery.customer.coupon.controller;

import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.coupon.model.Coupon;
import com.fooddelivery.customer.coupon.repository.CouponRepository;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/coupons")
public class CouponController {
  private final CouponRepository coupons;

  public CouponController(CouponRepository c) {
    coupons = c;
  }

  @GetMapping
  ApiResponse<List<CouponView>> all() {
    return ApiResponse.success(
        "Coupons loaded",
        coupons.findByActiveTrue().stream()
            .map(
                c ->
                    new CouponView(
                        c.getCode(),
                        c.getDescription(),
                        c.getDiscountType(),
                        c.getDiscountValue(),
                        c.getMinimumOrder(),
                        c.getMaximumDiscount(),
                        c.getExpiryDate()))
            .toList());
  }

  public record CouponView(
      String code,
      String description,
      Coupon.DiscountType discountType,
      java.math.BigDecimal discountValue,
      java.math.BigDecimal minimumOrder,
      java.math.BigDecimal maximumDiscount,
      java.time.Instant expiryDate) {}
}
