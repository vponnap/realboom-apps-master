package com.fooddelivery.customer.favorite.controller;

import com.fooddelivery.customer.catalog.dto.CatalogDtos.*;
import com.fooddelivery.customer.catalog.service.CatalogService;
import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.favorite.model.Favorite;
import com.fooddelivery.customer.favorite.repository.FavoriteRepository;
import com.fooddelivery.customer.security.CurrentCustomer;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/favorites")
public class FavoriteController {
  private final FavoriteRepository favorites;
  private final CatalogService catalog;
  private final CurrentCustomer current;

  public FavoriteController(FavoriteRepository f, CatalogService c, CurrentCustomer u) {
    favorites = f;
    catalog = c;
    current = u;
  }

  @PostMapping("/restaurants/{id}")
  ApiResponse<Void> addRestaurant(@PathVariable String id) {
    catalog.restaurantEntity(id);
    add(id, Favorite.FavoriteType.RESTAURANT);
    return ApiResponse.success("Restaurant saved", null);
  }

  @DeleteMapping("/restaurants/{id}")
  ApiResponse<Void> removeRestaurant(@PathVariable String id) {
    remove(id, Favorite.FavoriteType.RESTAURANT);
    return ApiResponse.success("Restaurant removed", null);
  }

  @GetMapping("/restaurants")
  ApiResponse<List<RestaurantView>> restaurants() {
    return ApiResponse.success(
        "Favorites loaded",
        favorites.findByCustomerIdAndType(current.id(), Favorite.FavoriteType.RESTAURANT).stream()
            .map(Favorite::getTargetId)
            .map(catalog::restaurantEntity)
            .map(catalog::restaurant)
            .toList());
  }

  @PostMapping("/foods/{id}")
  ApiResponse<Void> addFood(@PathVariable String id) {
    catalog.foodEntity(id);
    add(id, Favorite.FavoriteType.FOOD);
    return ApiResponse.success("Food saved", null);
  }

  @DeleteMapping("/foods/{id}")
  ApiResponse<Void> removeFood(@PathVariable String id) {
    remove(id, Favorite.FavoriteType.FOOD);
    return ApiResponse.success("Food removed", null);
  }

  @GetMapping("/foods")
  ApiResponse<List<FoodView>> foods() {
    return ApiResponse.success(
        "Favorites loaded",
        favorites.findByCustomerIdAndType(current.id(), Favorite.FavoriteType.FOOD).stream()
            .map(Favorite::getTargetId)
            .map(catalog::foodEntity)
            .map(catalog::food)
            .toList());
  }

  private void add(String id, Favorite.FavoriteType type) {
    if (favorites.findByCustomerIdAndTargetIdAndType(current.id(), id, type).isEmpty())
      favorites.save(Favorite.builder().customerId(current.id()).targetId(id).type(type).build());
  }

  private void remove(String id, Favorite.FavoriteType type) {
    favorites
        .findByCustomerIdAndTargetIdAndType(current.id(), id, type)
        .ifPresent(favorites::delete);
  }
}
