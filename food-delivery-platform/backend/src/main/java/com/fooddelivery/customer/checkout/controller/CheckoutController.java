package com.fooddelivery.customer.checkout.controller;

import com.fooddelivery.customer.checkout.service.CheckoutService;
import com.fooddelivery.customer.checkout.service.CheckoutService.CheckoutRequest;
import com.fooddelivery.customer.checkout.service.CheckoutService.CheckoutView;
import com.fooddelivery.customer.common.ApiResponse;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/checkout")
public class CheckoutController {
  private final CheckoutService checkout;

  public CheckoutController(CheckoutService checkout) {
    this.checkout = checkout;
  }

  @PostMapping
  ApiResponse<CheckoutView> checkout(
      @RequestHeader("Idempotency-Key") String idempotencyKey,
      @RequestBody CheckoutRequest request) {
    return ApiResponse.success("Checkout ready", checkout.create(request, idempotencyKey));
  }

  @GetMapping
  ApiResponse<CheckoutView> active() {
    return ApiResponse.success("Checkout loaded", checkout.getActive());
  }
}
