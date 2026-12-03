package com.fooddelivery.customer.food.repository;

import com.fooddelivery.customer.food.model.FoodItem;
import java.util.List;
import org.springframework.data.domain.*;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface FoodItemRepository extends MongoRepository<FoodItem, String> {
  List<FoodItem> findByRestaurantIdAndAvailableTrue(String restaurantId);

  List<FoodItem> findByCategoryIdAndAvailableTrue(String categoryId);

  Page<FoodItem> findByAvailableTrueAndNameContainingIgnoreCase(String name, Pageable p);

  List<FoodItem> findTop10ByAvailableTrueAndRecommendedTrueOrderByRatingDesc();
}
