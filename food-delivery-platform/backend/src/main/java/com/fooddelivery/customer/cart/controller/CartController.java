package com.fooddelivery.customer.cart.controller;

import static com.fooddelivery.customer.cart.dto.CartDtos.*;

import com.fooddelivery.customer.cart.service.CartService;
import com.fooddelivery.customer.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/cart")
public class CartController {
  private final CartService service;

  public CartController(CartService s) {
    service = s;
  }

  @GetMapping
  ApiResponse<CartView> get() {
    return ApiResponse.success("Cart loaded", service.get());
  }

  @PostMapping("/items")
  ApiResponse<CartView> add(@Valid @RequestBody AddItemRequest r) {
    return ApiResponse.success("Item added", service.add(r));
  }

  @PutMapping("/items/{id}")
  ApiResponse<CartView> update(@PathVariable String id, @RequestBody UpdateItemRequest r) {
    return ApiResponse.success("Cart updated", service.update(id, r));
  }

  @DeleteMapping("/items/{id}")
  ApiResponse<CartView> remove(@PathVariable String id) {
    return ApiResponse.success("Item removed", service.remove(id));
  }

  @DeleteMapping
  ApiResponse<Void> clear() {
    service.clear();
    return ApiResponse.success("Cart cleared", null);
  }

  @PostMapping("/apply-coupon")
  ApiResponse<CartView> coupon(@RequestBody ApplyCouponRequest r) {
    return ApiResponse.success("Coupon applied", service.applyCoupon(r.code()));
  }

  @DeleteMapping("/coupon")
  ApiResponse<CartView> removeCoupon() {
    return ApiResponse.success("Coupon removed", service.removeCoupon());
  }
}
