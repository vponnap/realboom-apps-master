package com.fooddelivery.customer.restaurant.repository;

import com.fooddelivery.customer.restaurant.model.Restaurant;
import java.util.List;
import org.springframework.data.domain.*;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RestaurantRepository extends MongoRepository<Restaurant, String> {
  Page<Restaurant> findByActiveTrue(Pageable p);

  List<Restaurant> findTop10ByActiveTrueOrderByRatingDesc();

  List<Restaurant> findTop10ByActiveTrueAndFeaturedTrueOrderByRatingDesc();

  Page<Restaurant> findByActiveTrueAndNameContainingIgnoreCase(String name, Pageable p);
}
