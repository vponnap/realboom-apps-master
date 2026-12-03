package com.fooddelivery.customer.catalog.controller;

import static com.fooddelivery.customer.catalog.dto.CatalogDtos.*;

import com.fooddelivery.customer.catalog.service.CatalogService;
import com.fooddelivery.customer.common.ApiResponse;
import java.util.List;
import org.springframework.data.domain.*;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@Validated
public class CatalogController {
  private final CatalogService service;

  public CatalogController(CatalogService s) {
    service = s;
  }

  @GetMapping("/home")
  ApiResponse<HomeView> home(
      @RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng) {
    return ApiResponse.success("Home loaded", service.home(lat, lng));
  }

  @GetMapping("/categories")
  ApiResponse<List<CategoryView>> categories() {
    return ApiResponse.success("Categories loaded", service.categories());
  }

  @GetMapping("/categories/{id}")
  ApiResponse<CategoryView> category(@PathVariable String id) {
    return ApiResponse.success("Category loaded", service.category(id));
  }

  @GetMapping("/categories/{id}/restaurants")
  ApiResponse<List<RestaurantView>> categoryRestaurants(@PathVariable String id) {
    return ApiResponse.success("Restaurants loaded", service.categoryRestaurants(id));
  }

  @GetMapping("/categories/{id}/foods")
  ApiResponse<List<FoodView>> categoryFoods(@PathVariable String id) {
    return ApiResponse.success("Foods loaded", service.categoryFoods(id));
  }

  @GetMapping("/restaurants")
  ApiResponse<Page<RestaurantView>> restaurants(
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size,
      @RequestParam(required = false) Double rating,
      @RequestParam(required = false) Boolean veg,
      @RequestParam(required = false) Integer deliveryTime,
      @RequestParam(required = false) String cuisine,
      @RequestParam(defaultValue = "rating") String sort) {
    return ApiResponse.success(
        "Restaurants loaded",
        service.restaurants(page, size, rating, veg, deliveryTime, cuisine, sort));
  }

  @GetMapping("/restaurants/{id}")
  ApiResponse<RestaurantDetail> restaurant(@PathVariable String id) {
    return ApiResponse.success("Restaurant loaded", service.restaurant(id));
  }

  @GetMapping("/restaurants/{id}/menu")
  ApiResponse<List<FoodView>> menu(@PathVariable String id) {
    return ApiResponse.success("Menu loaded", service.menu(id));
  }

  @GetMapping("/foods/{id}")
  ApiResponse<FoodDetail> food(@PathVariable String id) {
    return ApiResponse.success("Food item loaded", service.foodDetail(id));
  }

  @GetMapping("/restaurants/nearby")
  ApiResponse<List<CatalogService.NearbyRestaurant>> nearby(
      @RequestParam double lat,
      @RequestParam double lng,
      @RequestParam(defaultValue = "5") double radius) {
    return ApiResponse.success(
        "Nearby restaurants loaded", service.nearby(lat, lng, Math.min(radius, 25)));
  }
}
