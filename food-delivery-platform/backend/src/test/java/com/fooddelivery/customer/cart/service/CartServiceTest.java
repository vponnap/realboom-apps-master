package com.fooddelivery.customer.cart.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.customer.cart.dto.CartDtos.UpdateItemRequest;
import com.fooddelivery.customer.catalog.service.CatalogService;
import com.fooddelivery.customer.coupon.repository.CouponRepository;
import com.fooddelivery.customer.coupon.service.CouponUsageService;
import com.fooddelivery.customer.food.model.FoodItem;
import com.fooddelivery.customer.restaurant.model.Restaurant;
import com.fooddelivery.customer.security.CurrentCustomer;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class CartServiceTest {
  @Test
  void changingQuantityPreservesCustomizationAndImage() throws Exception {
    StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    ValueOperations<String, String> values = mock(ValueOperations.class);
    when(redis.opsForValue()).thenReturn(values);
    CurrentCustomer current = mock(CurrentCustomer.class);
    when(current.id()).thenReturn("customer");
    ObjectMapper json = new ObjectMapper();
    when(values.get("cart:customer"))
        .thenReturn(
            json.writeValueAsString(
                new CartService.RawCart(
                    "customer",
                    "restaurant",
                    List.of(new CartService.RawItem("food", 1, "Large", List.of("Raita"))),
                    null)));
    CatalogService catalog = mock(CatalogService.class);
    when(catalog.restaurantEntity("restaurant"))
        .thenReturn(
            Restaurant.builder()
                .restaurantId("restaurant")
                .deliveryFee(BigDecimal.ZERO)
                .packingCharge(BigDecimal.ZERO)
                .build());
    when(catalog.foodEntity("food"))
        .thenReturn(
            FoodItem.builder()
                .foodItemId("food")
                .restaurantId("restaurant")
                .name("Biryani")
                .price(new BigDecimal("200"))
                .imageUrl("/api/v1/media/images/food")
                .variants(List.of(new FoodItem.Variant("Large", new BigDecimal("300"))))
                .addons(List.of(new FoodItem.Addon("Raita", new BigDecimal("40"))))
                .build());
    CartService service =
        new CartService(
            redis,
            json,
            catalog,
            mock(CouponRepository.class),
            current,
            mock(CouponUsageService.class));
    var item = service.update("food", new UpdateItemRequest(2, null, null)).items().getFirst();
    assertEquals("Large", item.variant());
    assertEquals(List.of("Raita"), item.addons());
    assertEquals(new BigDecimal("680.00"), item.itemTotal());
    assertEquals("/api/v1/media/images/food", item.imageUrl());
  }
}
