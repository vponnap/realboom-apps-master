package com.fooddelivery.customer.restaurant.controller;

import com.fooddelivery.customer.catalog.service.CatalogService;
import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.coupon.controller.CouponController.CouponView;
import com.fooddelivery.customer.coupon.repository.CouponRepository;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/restaurants")
public class RestaurantOfferController {
  private final CouponRepository coupons;
  private final CatalogService catalog;

  public RestaurantOfferController(CouponRepository coupons, CatalogService catalog) {
    this.coupons = coupons;
    this.catalog = catalog;
  }

  @GetMapping("/{restaurantId}/offers")
  public ApiResponse<List<CouponView>> offers(@PathVariable String restaurantId) {
    catalog.restaurantEntity(restaurantId);
    List<CouponView> result =
        coupons.findOffersForRestaurant(restaurantId).stream()
            .map(
                coupon ->
                    new CouponView(
                        coupon.getCode(),
                        coupon.getDescription(),
                        coupon.getDiscountType(),
                        coupon.getDiscountValue(),
                        coupon.getMinimumOrder(),
                        coupon.getMaximumDiscount(),
                        coupon.getExpiryDate()))
            .toList();
    return ApiResponse.success("Restaurant offers loaded", result);
  }
}
