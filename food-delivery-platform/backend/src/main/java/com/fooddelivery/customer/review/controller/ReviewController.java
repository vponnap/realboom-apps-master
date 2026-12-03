package com.fooddelivery.customer.review.controller;

import com.fooddelivery.customer.common.ApiResponse;
import com.fooddelivery.customer.exception.BusinessException;
import com.fooddelivery.customer.order.model.Order;
import com.fooddelivery.customer.order.service.OrderService;
import com.fooddelivery.customer.review.model.Review;
import com.fooddelivery.customer.review.repository.ReviewRepository;
import com.fooddelivery.customer.security.CurrentCustomer;
import java.util.List;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReviewController {
  private final ReviewRepository reviews;
  private final OrderService orders;
  private final CurrentCustomer current;

  public ReviewController(ReviewRepository r, OrderService o, CurrentCustomer c) {
    reviews = r;
    orders = o;
    current = c;
  }

  @PostMapping("/reviews")
  ApiResponse<ReviewView> create(@RequestBody ReviewRequest r) {
    if (r.rating() < 1 || r.rating() > 5)
      throw new BusinessException(
          "INVALID_RATING", "Rating must be between 1 and 5", HttpStatus.BAD_REQUEST);
    Order order = orders.get(r.orderId());
    if (order.getOrderStatus() != Order.OrderStatus.DELIVERED)
      throw new BusinessException(
          "ORDER_NOT_DELIVERED", "Only delivered orders can be reviewed", HttpStatus.CONFLICT);
    Review value =
        reviews.save(
            Review.builder()
                .customerId(current.id())
                .orderId(order.getOrderId())
                .restaurantId(order.getRestaurantId())
                .foodItemId(r.foodItemId())
                .rating(r.rating())
                .comment(r.comment())
                .images(r.images())
                .build());
    return ApiResponse.success("Review submitted", ReviewView.of(value));
  }

  @GetMapping("/restaurants/{id}/reviews")
  ApiResponse<List<ReviewView>> restaurant(@PathVariable String id) {
    return ApiResponse.success(
        "Reviews loaded",
        reviews.findByRestaurantIdOrderByCreatedAtDesc(id).stream()
            .filter(review -> review.getStatus() == null || "VISIBLE".equals(review.getStatus()))
            .map(ReviewView::of)
            .toList());
  }

  @PutMapping("/reviews/{id}")
  ApiResponse<ReviewView> update(@PathVariable String id, @RequestBody ReviewRequest request) {
    if (request.rating() < 1 || request.rating() > 5) {
      throw new BusinessException(
          "INVALID_RATING", "Rating must be between 1 and 5", HttpStatus.BAD_REQUEST);
    }
    Review review = owned(id);
    review.setRating(request.rating());
    review.setComment(request.comment());
    review.setImages(request.images());
    return ApiResponse.success("Review updated", ReviewView.of(reviews.save(review)));
  }

  @DeleteMapping("/reviews/{id}")
  ApiResponse<Void> delete(@PathVariable String id) {
    reviews.delete(owned(id));
    return ApiResponse.success("Review deleted", null);
  }

  private Review owned(String id) {
    return reviews
        .findByReviewIdAndCustomerId(id, current.id())
        .orElseThrow(
            () ->
                new BusinessException(
                    "REVIEW_NOT_FOUND", "Review not found", HttpStatus.NOT_FOUND));
  }

  public record ReviewRequest(
      String orderId, String foodItemId, int rating, String comment, List<String> images) {}

  public record ReviewView(
      String id,
      String orderId,
      String restaurantId,
      String foodItemId,
      int rating,
      String comment,
      List<String> images,
      java.time.Instant createdAt) {
    static ReviewView of(Review r) {
      return new ReviewView(
          r.getReviewId(),
          r.getOrderId(),
          r.getRestaurantId(),
          r.getFoodItemId(),
          r.getRating(),
          r.getComment(),
          r.getImages(),
          r.getCreatedAt());
    }
  }
}
