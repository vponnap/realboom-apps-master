package com.fooddelivery.customer.cart.dto;

import java.math.BigDecimal;
import java.util.List;

public final class CartDtos {
  private CartDtos() {}

  public record AddItemRequest(
      String foodItemId, int quantity, String variant, List<String> addons) {}

  public record UpdateItemRequest(int quantity, String variant, List<String> addons) {}

  public record ApplyCouponRequest(String code) {}

  public record CartItemView(
      String foodItemId,
      String foodName,
      int quantity,
      BigDecimal unitPrice,
      String variant,
      List<String> addons,
      BigDecimal itemTotal,
      String imageUrl) {
    public CartItemView(
        String foodItemId,
        String foodName,
        int quantity,
        BigDecimal unitPrice,
        String variant,
        List<String> addons,
        BigDecimal itemTotal) {
      this(foodItemId, foodName, quantity, unitPrice, variant, addons, itemTotal, null);
    }
  }

  public record CartView(
      String customerId,
      String restaurantId,
      List<CartItemView> items,
      BigDecimal subtotal,
      BigDecimal discount,
      BigDecimal tax,
      BigDecimal deliveryFee,
      BigDecimal packingCharge,
      BigDecimal platformFee,
      BigDecimal grandTotal,
      String couponCode) {}
}
