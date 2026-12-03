package com.fooddelivery.customer.review.repository;

import com.fooddelivery.customer.review.model.Review;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ReviewRepository extends MongoRepository<Review, String> {
  List<Review> findByRestaurantIdOrderByCreatedAtDesc(String id);

  List<Review> findByFoodItemIdOrderByCreatedAtDesc(String id);

  Optional<Review> findByReviewIdAndCustomerId(String reviewId, String customerId);
}
