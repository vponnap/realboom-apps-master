package com.fooddelivery.customer.catalog.dto;

import com.fooddelivery.customer.food.model.FoodType;
import java.math.BigDecimal;
import java.util.List;

public final class CatalogDtos {
  private CatalogDtos() {}

  public record CategoryView(String id, String name, String description, String imageUrl) {}

  public record RestaurantView(
      String id,
      String name,
      String description,
      String logo,
      String coverImage,
      String address,
      String city,
      List<String> cuisines,
      double rating,
      int deliveryTime,
      BigDecimal deliveryFee,
      boolean open,
      boolean pureVeg,
      boolean featured) {}

  public record FoodView(
      String id,
      String restaurantId,
      String categoryId,
      String name,
      String description,
      String imageUrl,
      FoodType foodType,
      BigDecimal price,
      BigDecimal discountPrice,
      double rating,
      boolean available,
      boolean recommended,
      boolean bestseller,
      boolean customizable,
      List<?> variants,
      List<?> addons) {}

  public record RestaurantDetail(RestaurantView restaurant, List<FoodView> menu) {}

  public record FoodReviewView(String id, int rating, String comment, List<String> images) {}

  public record FoodDetail(
      FoodView food, RestaurantView restaurant, List<FoodReviewView> reviews) {}

  public record HomeView(
      List<CategoryView> categories,
      List<RestaurantView> recommended,
      List<RestaurantView> popular,
      List<RestaurantView> topRated,
      List<NearbyRestaurantView> nearby,
      List<OfferView> offers,
      List<FoodView> popularFoods,
      List<FoodView> previouslyOrdered,
      List<RestaurantView> favoriteRestaurants) {}

  public record NearbyRestaurantView(
      RestaurantView restaurant, double distanceKm, int deliveryEstimateMinutes) {}

  public record OfferView(
      String code,
      String description,
      String discountType,
      BigDecimal discountValue,
      BigDecimal minimumOrder,
      BigDecimal maximumDiscount,
      String restaurantId) {}

  public record SearchView(
      List<RestaurantView> restaurants, List<FoodView> foods, List<CategoryView> categories) {}
}
